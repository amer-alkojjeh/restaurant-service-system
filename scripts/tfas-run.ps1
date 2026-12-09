# TFAS-001 Gate 7: native Windows CLI/IDE parity for an already verified stack.
# The separate Gate 2 controller alone owns start/stop/recover and credentials.
[CmdletBinding()]
param(
    [Parameter(Position=0, Mandatory=$true)]
    [ValidateSet('api', 'browser', 'recovery', 'all', 'single')]
    [string] $Action,
    [Parameter(Position=1, Mandatory=$true)]
    [string] $RunId,
    [Parameter(Position=2)]
    [string] $NodeId = '',
    [ValidateSet('headless', 'headed')]
    [string] $BrowserMode = 'headless'
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function Deny([string] $Reason) { throw "TFAS runner refusal: $Reason" }
if ($env:OS -ne 'Windows_NT') { Deny 'use tfas-run.sh on POSIX hosts' }
if ($RunId -cnotmatch '^tfas-[0-9a-f]{16}$') { Deny 'invalid disposable run ID' }
if ($Action -eq 'single') {
    if ($NodeId -cnotmatch '^tests/external/(api|browser)/test_[a-z0-9_]+\.py::test_[a-z0-9_]+(\[[A-Za-z0-9_./-]+\])?$') {
        Deny 'only an allowlisted external pytest function node ID can run'
    }
} elseif ($NodeId) {
    Deny 'pytest node ID is only accepted for single-test execution'
}

$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$Lifecycle = Join-Path $PSScriptRoot 'test-e2e.ps1'
$Recovery = Join-Path $PSScriptRoot 'test-recovery.ps1'

function Verify {
    try {
        $Null = & powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File $Lifecycle status $RunId 2>&1
    } catch { Deny 'verified disposable run status could not execute' }
    if ($LASTEXITCODE -ne 0) { Deny 'verified disposable run status refused target' }
}
function InvokePython([string[]] $Parts) {
    & python @Parts
    if ($LASTEXITCODE -ne 0) { Deny 'external pytest execution failed' }
}
function InvokeRecovery {
    & powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File $Recovery run $RunId
    if ($LASTEXITCODE -ne 0) { Deny 'independent infrastructure recovery failed' }
}

Push-Location $Root
try {
    Verify

    # A Windows CPython install generally needs the pinned tzdata package.
    & python -c "from zoneinfo import ZoneInfo; ZoneInfo('Europe/Vienna')" 2>$null
    if ($LASTEXITCODE -ne 0) {
        Deny 'Europe/Vienna timezone unavailable; install the hash-locked Windows dependencies'
    }

    [void] (New-Item -ItemType Directory -Force -Path 'test-results')
    $Report = "test-results/tfas-$RunId-$Action.xml"
    switch ($Action) {
        'api' {
            InvokePython -Parts @('-m', 'pytest', 'tests/external/api', '-v', '--confcutdir=tests/external',
                '--tfas-run-id', $RunId, "--junitxml=$Report")
        }
        'browser' {
            InvokePython -Parts @('-m', 'pytest', 'tests/external/browser', '-v', '--confcutdir=tests/external',
                '--tfas-run-id', $RunId, '--tfas-browser-mode', $BrowserMode,
                "--junitxml=$Report")
        }
        'single' {
            InvokePython -Parts @('-m', 'pytest', $NodeId, '-vv', '--confcutdir=tests/external',
                '--tfas-run-id', $RunId, '--tfas-browser-mode', $BrowserMode,
                "--junitxml=$Report")
        }
        'recovery' { InvokeRecovery }
        'all' {
            InvokePython -Parts @('-m', 'pytest', 'tests/external/api',
                'tests/external/browser', '-v', '--confcutdir=tests/external', '--tfas-run-id', $RunId,
                '--tfas-browser-mode', $BrowserMode, "--junitxml=$Report")
            # Recovery starts only when all API and browser cases have passed.
            InvokeRecovery
        }
    }

    Verify
    Write-Output "PASS TFAS local/CI $Action on owned disposable run $RunId"
} finally {
    Pop-Location
}
