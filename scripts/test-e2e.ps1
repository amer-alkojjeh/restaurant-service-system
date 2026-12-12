# TFAS-001 Gate 2: native Windows PowerShell disposable lifecycle controller.
[CmdletBinding()]
param(
    [Parameter(Position = 0, Mandatory = $true)]
    [ValidateSet('start', 'status', 'stop', 'recover')]
    [string] $Action,
    [Parameter(Position = 1)]
    [string] $RunId = ''
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if ($env:OS -ne 'Windows_NT') { throw 'TFAS safety refusal: use test-e2e.sh on Linux/macOS' }

$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$StateRoot = Join-Path $Root '.test-runs'
$ComposeFile = Join-Path $Root 'infra/testing/compose.e2e.yml'
$Token = ''
$RunDir = ''
$EnvFile = ''
$OwnerFile = ''
$ManifestFile = ''
$DbName = ''
$VolumeName = ''
$NetworkName = ''
$FrontendUrl = ''
$BackendUrl = ''

function Deny([string] $Reason) { throw "TFAS safety refusal: $Reason" }

function InvokeDockerCli([string[]] $Parts) {
    try { $Output = & docker @Parts 2>&1 }
    catch { Deny 'Docker invocation failed' }
    if ($LASTEXITCODE -ne 0) { Deny 'Docker command failed' }
    return (($Output | ForEach-Object { [string] $_ }) -join [Environment]::NewLine).Trim()
}
function DockerExists([string[]] $Parts) {
    try { & docker @Parts 2>$null | Out-Null }
    catch { return $false }
    return ($LASTEXITCODE -eq 0)
}
function Compose([string[]] $Parts) {
    $Full = @('compose', '--project-name', $RunId, '--file', $ComposeFile, '--env-file', $EnvFile) + $Parts
    return (InvokeDockerCli -Parts $Full)
}

function CheckHost {
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { Deny 'docker CLI missing' }
    if ($env:DOCKER_HOST -or $env:DOCKER_CONTEXT) { Deny 'Docker endpoint/context overrides forbidden' }
    if (@(Get-ChildItem Env: | Where-Object { $_.Name -like 'TFAS_*' }).Count -ne 0) {
        Deny 'TFAS_* env overrides forbidden'
    }
    $Context = InvokeDockerCli -Parts @('context', 'show')
    $Endpoint = InvokeDockerCli -Parts @('context', 'inspect', $Context, '--format', '{{.Endpoints.docker.Host}}')
    if ($Endpoint -notmatch '^(unix|npipe)://') { Deny 'nonlocal Docker endpoint' }
    $OsType = InvokeDockerCli -Parts @('info', '--format', '{{.OSType}}')
    if ($OsType -ne 'linux') { Deny 'Linux container engine required' }
    [void] (InvokeDockerCli -Parts @('compose', 'version'))
}

function RunFields {
    if ($RunId -cnotmatch '^tfas-[0-9a-f]{16}$') { Deny 'invalid run ID' }
    $script:Token = $RunId.Substring(5)
    $script:DbName = "tfas_$Token"
    $script:RunDir = Join-Path $StateRoot $RunId
    $script:EnvFile = Join-Path $RunDir 'stack.env'
    $script:OwnerFile = Join-Path $RunDir 'owner.id'
    $script:ManifestFile = Join-Path $RunDir 'manifest.json'
    $script:VolumeName = $RunId + '_postgres_data'
    $script:NetworkName = $RunId + '_default'
}

function IsSymlink([string] $Path) {
    if (-not (Test-Path -LiteralPath $Path)) { return $false }
    return [bool]((Get-Item -LiteralPath $Path -Force).Attributes -band [IO.FileAttributes]::ReparsePoint)
}

function CheckState {
    RunFields
    foreach ($Path in @($StateRoot, $RunDir, $EnvFile, $OwnerFile, $ManifestFile)) {
        if (IsSymlink $Path) { Deny 'run-state symlinks are forbidden' }
    }
    if (-not (Test-Path -LiteralPath $RunDir -PathType Container) -or
        -not (Test-Path -LiteralPath $EnvFile -PathType Leaf) -or
        -not (Test-Path -LiteralPath $OwnerFile -PathType Leaf)) {
        Deny 'missing run identity/credential files'
    }
    if ((Get-Content -LiteralPath $OwnerFile -Raw).Trim() -cne $RunId) {
        Deny 'owner marker mismatch'
    }
    $Lines = @(Get-Content -LiteralPath $EnvFile)
    if ($Lines -cnotcontains "TFAS_RUN_ID=$RunId" -or
        $Lines -cnotcontains "TFAS_DB_NAME=$DbName" -or
        $Lines -cnotcontains "TFAS_ADMIN_EMAIL=tfas-admin-$Token@example.invalid") {
        Deny 'run credentials identity mismatch'
    }
}

function InspectLabel([string[]] $Parts) { return (InvokeDockerCli -Parts $Parts) }
function VerifyResources([bool] $Full) {
    $Ids = @( (InvokeDockerCli -Parts @('ps', '-aq', '--filter', "label=com.docker.compose.project=$RunId")) -split '\r?\n' |
        Where-Object { $_ -ne '' })
    foreach ($Cid in $Ids) {
        $Own = InspectLabel -Parts @('inspect', '--format', '{{index .Config.Labels "com.ameralkojjeh.tfas.run"}}', $Cid)
        $Kind = InspectLabel -Parts @('inspect', '--format', '{{index .Config.Labels "com.ameralkojjeh.tfas.kind"}}', $Cid)
        $Svc = InspectLabel -Parts @('inspect', '--format', '{{index .Config.Labels "com.docker.compose.service"}}', $Cid)
        if ($Own -cne $RunId -or $Kind -cne 'disposable-test') { Deny 'unowned project container' }
        if ($Svc -notin @('postgres', 'backend', 'frontend')) { Deny 'unexpected project service' }
    }
    if (DockerExists -Parts @('volume', 'inspect', $VolumeName)) {
        $Own = InspectLabel -Parts @('volume', 'inspect', '--format', '{{index .Labels "com.ameralkojjeh.tfas.run"}}', $VolumeName)
        $Kind = InspectLabel -Parts @('volume', 'inspect', '--format', '{{index .Labels "com.ameralkojjeh.tfas.kind"}}', $VolumeName)
        if ($Own -cne $RunId -or $Kind -cne 'disposable-volume') { Deny 'unowned DB volume' }
    } elseif ($Full) { Deny 'test DB volume missing' }
    if (DockerExists -Parts @('network', 'inspect', $NetworkName)) {
        $Own = InspectLabel -Parts @('network', 'inspect', '--format', '{{index .Labels "com.ameralkojjeh.tfas.run"}}', $NetworkName)
        $Kind = InspectLabel -Parts @('network', 'inspect', '--format', '{{index .Labels "com.ameralkojjeh.tfas.kind"}}', $NetworkName)
        if ($Own -cne $RunId -or $Kind -cne 'disposable-network') { Deny 'unowned project network' }
    } elseif ($Full) { Deny 'test network missing' }
    if ($Full) {
        if ($Ids.Count -ne 3) { Deny 'expected exactly 3 test containers' }
        foreach ($Svc in @('postgres', 'backend', 'frontend')) {
            if (-not (Compose -Parts @('ps', '-aq', $Svc))) { Deny "missing Compose service: $Svc" }
        }
    }
}

function VerifyMarker {
    $Marker = Compose -Parts @('exec', '-T', 'postgres', 'psql', '-X', '-qAt', '-v',
        'ON_ERROR_STOP=1', '-U', 'tfas_owner', '-d', $DbName,
        '-c', 'SELECT run_id FROM public.tfas_environment_identity;')
    if ($Marker -cne $RunId) { Deny 'test DB identity mismatch' }
}

function CheckBindings {
    $Frontend = Compose -Parts @('port', 'frontend', '80')
    $Backend = Compose -Parts @('port', 'backend', '8080')
    foreach ($Binding in @($Frontend, $Backend)) {
        if ($Binding -notmatch '^127\.0\.0\.1:(\d{1,5})$') { Deny 'non-loopback/invalid service binding' }
        $Port = [int] $Matches[1]
        if ($Port -lt 1 -or $Port -gt 65535) { Deny 'invalid service port' }
    }
    $script:FrontendUrl = "http://$Frontend"
    $script:BackendUrl = "http://$Backend"
}

function HttpStatus([string] $Url) {
    try {
        $Response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 2 -MaximumRedirection 0
        return [int] $Response.StatusCode
    } catch {
        if ($_.Exception.Response) { return [int] $_.Exception.Response.StatusCode }
        return 0
    }
}
function WaitForApp {
    for ($i = 0; $i -lt 90; $i++) {
        $Front = HttpStatus "$FrontendUrl/"
        $Api = HttpStatus "$FrontendUrl/api/v1/users"
        if ($Front -eq 200 -and $Api -eq 401) { return }
        Start-Sleep -Seconds 2
    }
    Deny 'application proxy did not reach expected 200/401 readiness'
}

function ComposeSql([string] $Sql) {
    # Use stdin, not -c: generated administrator passwords must not appear
    # in the host process argument list or command-line diagnostics.
    $Parts = @('compose', '--project-name', $RunId, '--file', $ComposeFile,
        '--env-file', $EnvFile, 'exec', '-T', 'postgres', 'psql',
        '-X', '-q', '-v', 'ON_ERROR_STOP=1', '-U', 'tfas_owner', '-d', $DbName)
    try { $Output = $Sql | & docker @Parts 2>&1 }
    catch { Deny 'disposable SQL bootstrap failed' }
    if ($LASTEXITCODE -ne 0) { Deny 'disposable SQL bootstrap failed' }
}

function Bootstrap {
    # Never create a table before Flyway startup; baseline-on-migrate needs an empty DB.
    $Sql = "CREATE TABLE public.tfas_environment_identity (run_id text PRIMARY KEY); INSERT INTO public.tfas_environment_identity(run_id) VALUES ('$RunId');"
    ComposeSql $Sql
    VerifyMarker
    $AdminLine = @(Get-Content -LiteralPath $EnvFile | Where-Object { $_ -clike 'TFAS_ADMIN_PASSWORD=*' })
    if ($AdminLine.Count -ne 1) { Deny 'missing/duplicate admin secret' }
    $Password = $AdminLine[0].Substring('TFAS_ADMIN_PASSWORD='.Length)
    if ($Password -cnotmatch '^[0-9a-f]{64}$') { Deny 'invalid generated admin secret' }
    $Sql = "CREATE EXTENSION IF NOT EXISTS pgcrypto; INSERT INTO application_user(admin,blocked,email,password,first_name,last_name) VALUES (TRUE,FALSE,'tfas-admin-$Token@example.invalid',crypt('$Password',gen_salt('bf',10)),'TFAS','Administrator');"
    ComposeSql $Sql
    Remove-Variable Password, Sql -ErrorAction SilentlyContinue
}

function RandomHex([int] $Bytes) {
    $Buffer = New-Object byte[] $Bytes
    $Rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $Rng.GetBytes($Buffer) } finally { $Rng.Dispose() }
    return ([BitConverter]::ToString($Buffer)).Replace('-', '').ToLowerInvariant()
}

function ProtectDirectory([string] $Path) {
    $Acl = Get-Acl -LiteralPath $Path
    $Acl.SetAccessRuleProtection($true, $false)
    $Identity = [Security.Principal.WindowsIdentity]::GetCurrent().User
    $Rights = [Security.AccessControl.FileSystemRights]::FullControl
    $Inheritance = [Security.AccessControl.InheritanceFlags]::ContainerInherit -bor [Security.AccessControl.InheritanceFlags]::ObjectInherit
    $Propagation = [Security.AccessControl.PropagationFlags]::None
    $Rule = [Security.AccessControl.FileSystemAccessRule]::new($Identity, $Rights, $Inheritance, $Propagation, 'Allow')
    $Acl.SetAccessRule($Rule)
    Set-Acl -LiteralPath $Path -AclObject $Acl
}

function WriteManifest {
    $Data = [ordered]@{
        schema_version = 1
        kind = 'disposable'
        run_id = $RunId
        project = $RunId
        frontend_url = $FrontendUrl
        backend_url = $BackendUrl
    }
    $Json = $Data | ConvertTo-Json -Compress
    [IO.File]::WriteAllText($ManifestFile, ($Json + [Environment]::NewLine))
}

function VerifyManifest {
    if ((IsSymlink $ManifestFile) -or
        -not (Test-Path -LiteralPath $ManifestFile -PathType Leaf)) {
        Deny 'disposable run manifest missing'
    }
    try { $Data = Get-Content -LiteralPath $ManifestFile -Raw | ConvertFrom-Json }
    catch { Deny 'unreadable test run manifest' }
    if ($Data.run_id -cne $RunId -or
        $Data.project -cne $RunId -or
        $Data.frontend_url -cne $FrontendUrl -or
        $Data.backend_url -cne $BackendUrl) {
        Deny 'test run manifest identity/endpoint mismatch'
    }
}

function StartRun {
    if ($RunId) { Deny 'start generates its own run ID' }
    CheckHost
    if (IsSymlink $StateRoot) { Deny 'state root is a symlink' }
    if (-not (Test-Path -LiteralPath $StateRoot)) { [void](New-Item -ItemType Directory -Path $StateRoot) }
    ProtectDirectory $StateRoot
    $script:RunId = 'tfas-' + (RandomHex 8)
    RunFields
    if (Test-Path -LiteralPath $RunDir) { Deny 'run ID collision' }
    [void](New-Item -ItemType Directory -Path $RunDir)
    ProtectDirectory $RunDir
    $DbPassword = RandomHex 32
    $JwtSecret = RandomHex 32
    $AdminPassword = RandomHex 32
    [IO.File]::WriteAllText($OwnerFile, ($RunId + [Environment]::NewLine))
    $Vars = @(
        "TFAS_RUN_ID=$RunId",
        "TFAS_DB_NAME=$DbName",
        "TFAS_DB_PASSWORD=$DbPassword",
        "TFAS_JWT_SECRET=$JwtSecret",
        "TFAS_ADMIN_EMAIL=tfas-admin-$Token@example.invalid",
        "TFAS_ADMIN_PASSWORD=$AdminPassword"
    ) -join [Environment]::NewLine
    [IO.File]::WriteAllText($EnvFile, ($Vars + [Environment]::NewLine))
    Remove-Variable DbPassword, JwtSecret, AdminPassword, Vars
    CheckState
    if (InvokeDockerCli -Parts @('ps', '-aq', '--filter', "label=com.docker.compose.project=$RunId")) {
        Deny 'run already has project containers'
    }
    if (DockerExists -Parts @('volume', 'inspect', $VolumeName)) { Deny 'run volume exists' }
    if (DockerExists -Parts @('network', 'inspect', $NetworkName)) { Deny 'run network exists' }
    Write-Output "Run ID: $RunId"
    Write-Output "If startup fails, use: .\scripts\test-e2e.ps1 recover $RunId"
    [void](Compose -Parts @('up', '--detach', '--build'))
    VerifyResources $true
    CheckBindings
    WaitForApp
    Bootstrap
    WriteManifest
    Write-Output "READY $RunId"
    Write-Output "Frontend: $FrontendUrl"
    Write-Output "Backend: $BackendUrl"
    Write-Output 'Credentials remain in protected local state; never commit them.'
}

function StatusRun {
    CheckState
    CheckHost
    VerifyResources $true
    VerifyMarker
    CheckBindings
    VerifyManifest
    Write-Output "READY $RunId"
    Write-Output "Frontend: $FrontendUrl"
    Write-Output "Backend: $BackendUrl"
}

function StopRun([bool] $Recovery) {
    CheckState
    CheckHost
    VerifyResources (-not $Recovery)
    if (-not $Recovery) {
        VerifyMarker
        CheckBindings
        VerifyManifest
    }
    [void](Compose -Parts @('down', '--volumes'))
    if (InvokeDockerCli -Parts @('ps', '-aq', '--filter', "label=com.docker.compose.project=$RunId")) {
        Deny 'project containers remain after cleanup'
    }
    if (DockerExists -Parts @('volume', 'inspect', $VolumeName)) { Deny 'test volume remains' }
    if (DockerExists -Parts @('network', 'inspect', $NetworkName)) { Deny 'test network remains' }
    Remove-Item -LiteralPath $EnvFile -Force
    Remove-Item -LiteralPath $OwnerFile -Force
    if (Test-Path -LiteralPath $ManifestFile) { Remove-Item -LiteralPath $ManifestFile -Force }
    Remove-Item -LiteralPath $RunDir -Force
    Write-Output "Removed verified disposable run: $RunId"
}

switch ($Action) {
    'start'   { StartRun }
    'status'  { StatusRun }
    'stop'    { StopRun $false }
    'recover' { StopRun $true }
}
