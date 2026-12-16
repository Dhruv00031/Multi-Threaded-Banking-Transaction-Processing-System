$ErrorActionPreference = 'Stop'

$repositoryRoot = Resolve-Path (Join-Path $PSScriptRoot '..')
$evidencePath = Join-Path $repositoryRoot 'docs\performance\benchmark-results.json'
$snapshotDirectory = Join-Path $repositoryRoot 'backend\src\main\resources\benchmark'
$snapshotPath = Join-Path $snapshotDirectory 'benchmark-results.json'

if (-not (Test-Path -LiteralPath $evidencePath -PathType Leaf)) {
    throw 'The authoritative benchmark evidence file is missing.'
}

$evidence = @(Get-Content -LiteralPath $evidencePath -Raw | ConvertFrom-Json)
if ($evidence.Count -eq 0) {
    throw 'The authoritative benchmark evidence contains no runs.'
}

$eligible = @($evidence | Where-Object {
    $_.status -eq 'PASSED' -and
    $_.operationCount -gt 0 -and
    $_.workerCount -gt 0 -and
    $_.measuredElapsedMilliseconds -gt 0 -and
    $_.successfulTransactionsPerSecond -gt 0 -and
    -not [string]::IsNullOrWhiteSpace($_.workloadFingerprint) -and
    $_.balanceReconciled -eq $true -and
    $_.committedSuccesses -eq $_.operationCount -and
    $_.accountBalanceMismatchCount -eq 0 -and
    $_.negativeBalanceCount -eq 0 -and
    [decimal]$_.expectedSystemBalance -eq [decimal]$_.actualSystemBalance
})

$groups = @($eligible | Group-Object {
    "$($_.operationCount)|$($_.workloadFingerprint)"
})
$selectedGroup = $groups |
    Sort-Object `
        @{ Expression = { [long]$_.Group[0].operationCount }; Descending = $true },
        @{ Expression = { @($_.Group.workerCount | Select-Object -Unique).Count }; Descending = $true },
        @{ Expression = { $_.Count }; Descending = $true },
        @{ Expression = { $_.Name }; Descending = $false } |
    Select-Object -First 1

if ($null -eq $selectedGroup -or $selectedGroup.Count -eq 0) {
    throw 'No passed, balance-reconciled, comparable benchmark runs are available.'
}

$selectedHasBaseline = @($selectedGroup.Group | Where-Object { $_.workerCount -eq 1 }).Count -gt 0
if (-not $selectedHasBaseline) {
    throw 'The selected benchmark comparison does not contain a one-worker baseline.'
}

$sanitizedRuns = foreach ($run in $evidence) {
    $counterValues = $run.databaseCounterDeltas.counters
    [ordered]@{
        runId = $run.runId
        status = $run.status
        startedAt = $run.startedAt
        workerCount = $run.workerCount
        operationCount = $run.operationCount
        workloadFingerprint = $run.workloadFingerprint
        measuredElapsedMilliseconds = $run.measuredElapsedMilliseconds
        committedSuccesses = $run.committedSuccesses
        successfulTransactionsPerSecond = $run.successfulTransactionsPerSecond
        balanceReconciled = $run.balanceReconciled
        expectedSystemBalance = $run.expectedSystemBalance
        actualSystemBalance = $run.actualSystemBalance
        accountBalanceMismatchCount = $run.accountBalanceMismatchCount
        negativeBalanceCount = $run.negativeBalanceCount
        endToEndLatency = [ordered]@{
            averageMilliseconds = $run.endToEndLatency.averageMilliseconds
            p50Milliseconds = $run.endToEndLatency.p50Milliseconds
            p95Milliseconds = $run.endToEndLatency.p95Milliseconds
            p99Milliseconds = $run.endToEndLatency.p99Milliseconds
        }
        hikariMaximumPoolSize = $run.hikariMaximumPoolSize
        poolObservations = [ordered]@{
            maximumThreadsAwaitingConnection = $run.poolObservations.maximumThreadsAwaitingConnection
        }
        databaseCounterDeltas = [ordered]@{
            available = $run.databaseCounterDeltas.available
            counters = [ordered]@{
                Innodb_row_lock_waits = if ($run.databaseCounterDeltas.available) {
                    $counterValues.Innodb_row_lock_waits
                } else { $null }
                Innodb_row_lock_time = if ($run.databaseCounterDeltas.available) {
                    $counterValues.Innodb_row_lock_time
                } else { $null }
            }
        }
    }
}

New-Item -ItemType Directory -Path $snapshotDirectory -Force | Out-Null
$json = ConvertTo-Json -InputObject @($sanitizedRuns) -Depth 8
[System.IO.File]::WriteAllText(
    $snapshotPath,
    $json + [Environment]::NewLine,
    [System.Text.UTF8Encoding]::new($false))

Write-Output "Prepared sanitized benchmark dashboard snapshot with $($sanitizedRuns.Count) runs."
