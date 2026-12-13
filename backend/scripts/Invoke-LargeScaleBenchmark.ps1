[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet(100, 1000, 50000)]
    [int]$Operations,

    [Parameter(Mandatory = $true)]
    [ValidateSet(1, 5, 10, 20)]
    [int]$WorkerCount,

    [switch]$ConfirmBenchmark,

    [string]$MavenExecutable = 'mvn.cmd'
)

$ErrorActionPreference = 'Stop'

if (-not $ConfirmBenchmark) {
    throw 'Pass -ConfirmBenchmark to opt in to database writes.'
}

if ([string]::IsNullOrWhiteSpace($env:DB_URL) -or
    $env:DB_URL -notmatch '^jdbc:mysql://[^/]+/banking_test_db(?:\?.*)?$') {
    throw 'DB_URL must select the dedicated banking_test_db MySQL database.'
}

if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) {
    throw 'Set DB_PASSWORD in the current PowerShell process before running the benchmark.'
}

$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$environmentNames = @(
    'DB_LARGE_SCALE_BENCHMARK',
    'LARGE_SCALE_BENCHMARK_OPERATIONS',
    'TRANSACTION_WORKER_COUNT',
    'TRANSACTION_QUEUE_CAPACITY',
    'TRANSACTION_SHUTDOWN_TIMEOUT_SECONDS'
)
$previousEnvironment = @{}
foreach ($name in $environmentNames) {
    $previousEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}

$locationChanged = $false
try {
    $env:DB_LARGE_SCALE_BENCHMARK = 'true'
    $env:LARGE_SCALE_BENCHMARK_OPERATIONS = [string]$Operations
    $env:TRANSACTION_WORKER_COUNT = [string]$WorkerCount
    $env:TRANSACTION_QUEUE_CAPACITY = '100'
    $env:TRANSACTION_SHUTDOWN_TIMEOUT_SECONDS = '30'

    Push-Location $repositoryRoot
    $locationChanged = $true
    Write-Host "Starting opt-in MySQL benchmark: operations=$Operations workers=$WorkerCount."
    Write-Host 'The test writes uniquely prefixed rows to banking_test_db and retains them for verification.'

    & $MavenExecutable '-f' 'backend\pom.xml' `
        '-Dtest=MySqlLargeScaleTransactionBenchmarkIT' 'test'
    if ($LASTEXITCODE -ne 0) {
        throw "Maven benchmark test failed with exit code $LASTEXITCODE."
    }
}
finally {
    if ($locationChanged) {
        Pop-Location
    }
    foreach ($name in $environmentNames) {
        [Environment]::SetEnvironmentVariable(
            $name,
            $previousEnvironment[$name],
            'Process')
    }
}
