# Windows fake-Docker harness for TFAS-001 safety tests.
# It mocks docker in PROCESS MEMORY, never executing a Docker binary/daemon.
[CmdletBinding()]
param(
    [Parameter(Position=0,Mandatory=$true)]
    [string] $Action,
    [Parameter(Position=1)]
    [string] $RunId = ''
)
$ErrorActionPreference = 'Stop'

function global:docker {
    param([Parameter(ValueFromRemainingArguments=$true)][string[]] $Parts)
    $global:LASTEXITCODE = 0
    $Mode = $env:FAKE_TFAS_MODE
    $Run = $env:FAKE_TFAS_RUN
    $Log = $env:FAKE_TFAS_LOG
    $Stopped = $env:FAKE_TFAS_STOPPED
    [IO.File]::AppendAllText($Log, (($Parts -join ' ') + [Environment]::NewLine))
    $Index = [Array]::IndexOf($Parts, '--format')
    $Template = if ($Index -ge 0 -and $Parts.Length -gt ($Index + 1)) { $Parts[$Index+1] } else { '' }

    if ($Parts[0] -eq 'context') {
        if ($Parts[1] -eq 'show') { Write-Output 'default'; return }
        if ($Parts[1] -eq 'inspect') {
            if ($Mode -eq 'remote') { Write-Output 'ssh://untrusted.invalid' }
            else { Write-Output 'unix:///var/run/docker.sock' }
            return
        }
    }
    if ($Parts[0] -eq 'info') { Write-Output 'linux'; return }
    if ($Parts[0] -eq 'ps' -and $Parts[1] -eq '-aq') {
        if (-not (Test-Path -LiteralPath $Stopped)) {
            Write-Output 'c-postgres'
            Write-Output 'c-backend'
            Write-Output 'c-frontend'
        }
        return
    }
    if ($Parts[0] -eq 'inspect') {
        $Cid = $Parts[-1]
        $Service = switch ($Cid) {
            'c-postgres' { 'postgres' }
            'c-backend' { 'backend' }
            'c-frontend' { 'frontend' }
            default { '' }
        }
        if (-not $Service) { $global:LASTEXITCODE=1; return }
        if ($Template.Contains('com.docker.compose.service')) { Write-Output $Service; return }
        if ($Template.Contains('com.ameralkojjeh.tfas.kind')) { Write-Output 'disposable-test'; return }
        if ($Template.Contains('com.ameralkojjeh.tfas.run')) {
            if ($Mode -eq 'bad-container') { Write-Output 'tfas-0000000000000000' }
            else { Write-Output $Run }
            return
        }
    }
    if ($Parts[0] -in @('volume','network') -and $Parts[1] -eq 'inspect') {
        if (Test-Path -LiteralPath $Stopped) { $global:LASTEXITCODE=1; return }
        if (-not $Template) { return }
        if ($Template.Contains('com.ameralkojjeh.tfas.kind')) {
            if ($Parts[0] -eq 'volume') { Write-Output 'disposable-volume' }
            else { Write-Output 'disposable-network' }
            return
        }
        if ($Template.Contains('com.ameralkojjeh.tfas.run')) {
            if (($Parts[0] -eq 'volume' -and $Mode -eq 'bad-volume') -or
                ($Parts[0] -eq 'network' -and $Mode -eq 'bad-network')) {
                Write-Output 'tfas-0000000000000000'
            } else { Write-Output $Run }
            return
        }
    }
    if ($Parts[0] -eq 'compose') {
        if ($Parts[1] -eq 'version') { Write-Output 'Docker Compose version v2'; return }
        $ProjectIndex = [Array]::IndexOf($Parts,'--project-name')
        $FileIndex = [Array]::IndexOf($Parts,'--file')
        if ($ProjectIndex -lt 0 -or $FileIndex -lt 0 -or
            $Parts[$ProjectIndex+1] -cne $Run -or
            -not $Parts[$FileIndex+1].EndsWith('compose.e2e.yml')) {
            $global:LASTEXITCODE = 2; return
        }
        $PsIndex = [Array]::IndexOf($Parts,'ps')
        if ($PsIndex -ge 0) {
            if (Test-Path -LiteralPath $Stopped) { return }
            $Service = $Parts[-1]
            switch ($Service) {
                'postgres' { Write-Output 'c-postgres' }
                'backend' { Write-Output 'c-backend' }
                'frontend' { Write-Output 'c-frontend' }
            }
            return
        }
        $PortIndex = [Array]::IndexOf($Parts,'port')
        if ($PortIndex -ge 0) {
            if ($Mode -eq 'bad-port') { Write-Output '0.0.0.0:42123' }
            elseif ($Parts[$PortIndex+1] -eq 'frontend') { Write-Output '127.0.0.1:42123' }
            else { Write-Output '127.0.0.1:42124' }
            return
        }
        if ([Array]::IndexOf($Parts,'exec') -ge 0) {
            if ($Mode -eq 'missing-marker') { $global:LASTEXITCODE=2; return }
            if ($Mode -eq 'wrong-marker') { Write-Output 'tfas-0000000000000000' }
            else { Write-Output $Run }
            return
        }
        if ([Array]::IndexOf($Parts,'down') -ge 0) {
            [IO.File]::WriteAllText($Stopped, 'stopped')
            return
        }
        if ([Array]::IndexOf($Parts,'up') -ge 0) { return }
    }
    $global:LASTEXITCODE = 2
}

& (Join-Path $PSScriptRoot 'test-e2e.ps1') -Action $Action -RunId $RunId
