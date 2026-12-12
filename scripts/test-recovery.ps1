# TFAS-001 Gate 6: native Windows infrastructure-only recovery verification.
# Only accepts Gate 2 controller-created, locally verified disposable Docker runs.
[CmdletBinding()]
param(
    [Parameter(Position=0, Mandatory=$true)]
    [ValidateSet('run')]
    [string] $Action,
    [Parameter(Position=1, Mandatory=$true)]
    [string] $RunId
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
function Deny([string] $Reason) { throw "TFAS recovery refusal: $Reason" }
if ($env:OS -ne 'Windows_NT') { Deny 'use test-recovery.sh on Linux/macOS' }
if ($RunId -cnotmatch '^tfas-[0-9a-f]{16}$') { Deny 'invalid disposable run ID' }

$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$Token = $RunId.Substring(5)
$DbName = "tfas_$Token"
$EnvFile = Join-Path (Join-Path (Join-Path $Root '.test-runs') $RunId) 'stack.env'
$ComposeFile = Join-Path $Root 'infra/testing/compose.e2e.yml'
$Lifecycle = Join-Path $PSScriptRoot 'test-e2e.ps1'

function Verify {
    # Gate 2 checks Docker locality, resource ownership, DB identity,
    # manifest and loopback bindings before each potentially destructive call.
    try {
        $Null = & powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File $Lifecycle status $RunId 2>&1
    } catch { Deny 'disposable stack verification failed' }
    if ($LASTEXITCODE -ne 0) { Deny 'disposable stack verification refused target' }
}
function InvokeCompose([string[]] $Parts) {
    $Full = @('compose','--project-name',$RunId,'--file',$ComposeFile,
              '--env-file',$EnvFile) + $Parts
    try { $Output = & docker @Full 2>&1 }
    catch { Deny 'scoped Docker/Compose invocation failed' }
    if ($LASTEXITCODE -ne 0) { Deny 'scoped Docker/Compose invocation failed' }
    return (($Output | ForEach-Object { [string] $_ }) -join [Environment]::NewLine).Trim()
}
function Sql([string] $Database, [string] $Statement) {
    # Pipe SQL via stdin; never expose credentials in process arguments or logs.
    $Full = @('compose','--project-name',$RunId,'--file',$ComposeFile,
              '--env-file',$EnvFile,'exec','-T','postgres','psql',
              '-X','-qAt','-v','ON_ERROR_STOP=1','-U','tfas_owner','-d',$Database)
    try { $Output = $Statement | & docker @Full 2>&1 }
    catch { Deny 'scoped SQL verification failed' }
    if ($LASTEXITCODE -ne 0) { Deny 'scoped SQL verification failed' }
    return (($Output | ForEach-Object { [string] $_ }) -join [Environment]::NewLine).Trim()
}
function NewNonce {
    $Bytes = New-Object byte[] 6
    $Rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $Rng.GetBytes($Bytes) } finally { $Rng.Dispose() }
    return ([BitConverter]::ToString($Bytes)).Replace('-','').ToLowerInvariant()
}

Verify
$Nonce = NewNonce
if ($Nonce -cnotmatch '^[0-9a-f]{12}$') { Deny 'invalid generated recovery nonce' }
$ProbeId = "tfas-probe-$Nonce"
$RestoreDb = "tfas_restore_$($Token)_$Nonce"
$DumpPath = "/tmp/tfas-recovery-$Token-$Nonce.dump"

# REC-07: disposable-only synthetic persistence probe.
$ProbeSql = @"
CREATE TABLE IF NOT EXISTS public.tfas_recovery_probe (
    run_id text NOT NULL, probe_id text PRIMARY KEY
);
INSERT INTO public.tfas_recovery_probe(run_id, probe_id)
VALUES ('$RunId', '$ProbeId');
"@
[void](Sql $DbName $ProbeSql)
$Before = InvokeCompose -Parts @('ps','-q','postgres')
if (-not $Before) { Deny 'PostgreSQL container is missing' }

# REC-08: verified project and its named volume alone are touched.
Verify
[void](InvokeCompose -Parts @('up','--detach','--force-recreate','--no-deps','postgres'))
$After = InvokeCompose -Parts @('ps','-q','postgres')
if (-not $After -or $After -ceq $Before) { Deny 'PostgreSQL container was not recreated' }
$Ready = $false
for ($Attempt = 0; $Attempt -lt 30; $Attempt++) {
    try {
        [void](InvokeCompose -Parts @('exec','-T','postgres','pg_isready','-U','tfas_owner','-d',$DbName))
        $Ready = $true
        break
    } catch { Start-Sleep -Seconds 2 }
}
if (-not $Ready) { Deny 'recreated PostgreSQL container did not become ready' }
Verify
$ProbeCount = Sql $DbName "SELECT COUNT(*) FROM public.tfas_recovery_probe WHERE run_id='$RunId' AND probe_id='$ProbeId';"
if ($ProbeCount -cne '1') { Deny 'persistence probe was not retained' }
Write-Output 'PASS REC-07/08: persistence probe survives owned PostgreSQL container recreation'

# Only REST-based synthetic fixtures. No API test case is imported or executed.
Push-Location $Root
try {
    $Seed = & python -m infra.testing.recovery.seed_records $RunId 2>$null
    if ($LASTEXITCODE -ne 0) { Deny 'REST source seeding failed' }
} finally { Pop-Location }
if ($Seed -isnot [string]) { Deny 'invalid synthetic recovery seed' }
$Fields = @($Seed.Trim() -split '\|')
if ($Fields.Count -ne 4) { Deny 'invalid synthetic recovery seed format' }
$WaiterEmail = $Fields[0]
$DishId = $Fields[1]
$ReservationId = $Fields[2]
$Invoice = $Fields[3]
if ($WaiterEmail -cnotmatch "^tfas-waiter-$Token-[0-9a-f]{12}@example\.invalid$" -or
    $DishId -cnotmatch '^[0-9]{1,19}$' -or
    $ReservationId -cnotmatch '^[0-9]{1,19}$' -or
    $Invoice -cnotmatch '^[0-9]{1,19}$') { Deny 'invalid synthetic recovery source identifiers' }

# REC-01..03: identical six-count baseline to the original smoke.
$CountsSql = @"
SELECT
 (SELECT COUNT(*) FROM application_user WHERE email='tfas-admin-$Token@example.invalid'),
 (SELECT COUNT(*) FROM application_user WHERE email='$WaiterEmail'),
 (SELECT COUNT(*) FROM dish WHERE id=$DishId),
 (SELECT COUNT(*) FROM reservation WHERE id=$ReservationId),
 (SELECT COUNT(*) FROM bill WHERE invoice_id=$Invoice AND OCTET_LENGTH(pdf)>100),
 (SELECT COUNT(*) FROM purchase WHERE invoice_id=$Invoice);
"@
Verify
$Original = Sql $DbName $CountsSql
if ($Original -cne '1|1|1|1|1|2') { Deny 'source record counts violate frozen parity' }
Write-Output 'PASS REC-01/03: decimal invoice and six source record counts'

# REC-04..06: never restore into the application database.
$Exists = Sql $DbName "SELECT COUNT(*) FROM pg_database WHERE datname='$RestoreDb';"
if ($Exists -cne '0') { Deny 'temporary restore target already exists' }
Verify
[void](InvokeCompose -Parts @('exec','-T','postgres','pg_dump','-U','tfas_owner',
                       '-Fc','-f',$DumpPath,$DbName))
Verify
$Exists = Sql $DbName "SELECT COUNT(*) FROM pg_database WHERE datname='$RestoreDb';"
if ($Exists -cne '0') { Deny 'temporary restore target is no longer absent' }
[void](InvokeCompose -Parts @('exec','-T','postgres','createdb','-U','tfas_owner',$RestoreDb))
[void](InvokeCompose -Parts @('exec','-T','postgres','pg_restore','--exit-on-error',
                       '--no-owner','-U','tfas_owner','-d',$RestoreDb,$DumpPath))
Verify
$RestoredMarker = Sql $RestoreDb 'SELECT run_id FROM public.tfas_environment_identity;'
if ($RestoredMarker -cne $RunId) { Deny 'restored disposable database identity mismatch' }
$Restored = Sql $RestoreDb $CountsSql
if ($Restored -cne $Original -or $Restored -cne '1|1|1|1|1|2') {
    Deny 'restored record counts differ from source'
}
Write-Output 'PASS REC-04/06: pg_dump and separate pg_restore preserve six record counts'

# Cleanup only the verified generated restore DB and archive inside this stack.
Verify
if ((Sql $RestoreDb 'SELECT run_id FROM public.tfas_environment_identity;') -cne $RunId) {
    Deny 'restore identity lost before scoped cleanup'
}
[void](InvokeCompose -Parts @('exec','-T','postgres','dropdb','-U','tfas_owner',$RestoreDb))
[void](InvokeCompose -Parts @('exec','-T','postgres','rm','-f','--',$DumpPath))
Write-Output 'PASS TFAS Gate 6: independent disposable database recovery verification'
