(function () {
  "use strict";

  const numberFormat = new Intl.NumberFormat("en-IN", { maximumFractionDigits: 3 });

  function displayNumber(value, digits) {
    if (value === null || value === undefined || !Number.isFinite(Number(value))) return "Not available";
    return new Intl.NumberFormat("en-IN", {
      minimumFractionDigits: digits,
      maximumFractionDigits: digits
    }).format(Number(value));
  }

  function addCard(container, label, value) {
    const card = document.createElement("article");
    card.className = "analytics-card";
    const heading = document.createElement("div");
    heading.className = "analytics-card-label";
    heading.textContent = label;
    const content = document.createElement("div");
    content.className = "analytics-card-value";
    content.textContent = value;
    card.append(heading, content);
    container.appendChild(card);
  }

  function addTableCell(row, value) {
    const cell = document.createElement("td");
    cell.textContent = value === null || value === undefined ? "Not available" : String(value);
    row.appendChild(cell);
  }

  function asCategories(runs, valueMapper) {
    return runs.map(function (run) {
      return { label: run.workerCount + " workers", values: valueMapper(run) };
    });
  }

  function drawChart(id, runs, series, valueMapper, label, formatter) {
    BankingCharts.renderGroupedBars(
      document.getElementById(id),
      asCategories(runs, valueMapper),
      series,
      label,
      formatter);
  }

  function renderInterpretation(runs) {
    const sorted = runs.slice().sort(function (left, right) {
      return left.workerCount - right.workerCount;
    });
    const best = runs.reduce(function (current, run) {
      return run.successfulTransactionsPerSecond > current.successfulTransactionsPerSecond ? run : current;
    }, runs[0]);
    const text = document.createElement("p");
    text.textContent = "The highest observed throughput was "
      + displayNumber(best.successfulTransactionsPerSecond, 3) + " successful TPS at "
      + best.workerCount + " workers. These are historical measurements, not live service throughput.";
    const changes = document.createElement("ul");
    for (let index = 1; index < sorted.length; index += 1) {
      const previous = sorted[index - 1];
      const current = sorted[index];
      const percent = (current.successfulTransactionsPerSecond
        / previous.successfulTransactionsPerSecond - 1) * 100;
      const item = document.createElement("li");
      item.textContent = "From " + previous.workerCount + " to " + current.workerCount
        + " workers, observed throughput " + (percent >= 0 ? "increased " : "decreased ")
        + displayNumber(Math.abs(percent), 2) + "%.";
      changes.appendChild(item);
    }
    const scaling = document.createElement("p");
    scaling.textContent = "The observed gains show diminishing returns: throughput does not increase proportionally with worker count, and the 20-worker run is below the 10-worker result.";
    const twenty = runs.find(function (run) { return run.workerCount === 20; });
    const baseline = runs.find(function (run) { return run.workerCount === 1; });
    const tail = document.createElement("p");
    if (twenty && baseline && twenty.p50LatencyMilliseconds < baseline.p50LatencyMilliseconds) {
      const tailIncreased = twenty.p95LatencyMilliseconds > baseline.p95LatencyMilliseconds
        && twenty.p99LatencyMilliseconds > baseline.p99LatencyMilliseconds;
      tail.textContent = "The 20-worker run had a lower median latency than the 1-worker run, while its P95/P99 latency was "
        + displayNumber(twenty.p95LatencyMilliseconds, 3) + " / "
        + displayNumber(twenty.p99LatencyMilliseconds, 3) + " ms. Higher concurrency improved median latency in that comparison"
        + (tailIncreased ? " but increased both tail percentiles." : ".");
    } else {
      tail.textContent = "Median and tail latency differ by configuration; compare P50, P95, and P99 separately rather than relying on throughput alone.";
    }
    const pool = document.createElement("p");
    const connectionWaitSamples = runs
      .map(function (run) { return run.peakThreadsAwaitingConnection; })
      .filter(function (value) { return Number.isFinite(value); });
    const connectionWaitRange = connectionWaitSamples.length
      ? "ranged from " + Math.min.apply(null, connectionWaitSamples) + " to "
        + Math.max.apply(null, connectionWaitSamples)
      : "were unavailable";
    pool.textContent = "The HikariCP maximum pool size remained "
      + best.hikariMaximumPoolSize + " connections across the selected comparison. Peak sampled "
      + "connection-waiting threads " + connectionWaitRange
      + ". The recorded InnoDB row-lock counters are database-wide and indicate observed waits, "
      + "not a process-only attribution.";
    const container = document.getElementById("benchmark-interpretation");
    container.replaceChildren(text, changes, scaling, tail, pool);
  }

  function renderDashboard(data) {
    const runs = data.runs;
    const best = runs.reduce(function (current, run) {
      return run.successfulTransactionsPerSecond > current.successfulTransactionsPerSecond ? run : current;
    }, runs[0]);
    const cards = document.getElementById("benchmark-cards");
    cards.replaceChildren();
    addCard(cards, "Measured transactions", numberFormat.format(data.totalMeasuredOperations));
    addCard(cards, "Successful transactions", numberFormat.format(data.successfulTransactions));
    addCard(cards, "Highest observed throughput", displayNumber(best.successfulTransactionsPerSecond, 3) + " TPS");
    addCard(cards, "Best observed worker configuration", best.workerCount + " workers");
    addCard(cards, "Success rate", displayNumber(data.successRatePercent, 2) + "%");
    addCard(cards, "Balance mismatches", numberFormat.format(data.accountBalanceMismatchCount));

    document.getElementById("benchmark-source").textContent = "Evidence source: " + data.evidenceSource
      + ". Run timestamps below are the recorded benchmark start times.";
    document.getElementById("benchmark-basis").textContent = data.comparisonBasis;
    const tbody = document.getElementById("benchmark-table");
    tbody.replaceChildren();
    runs.forEach(function (run) {
      const row = document.createElement("tr");
      [
        BankingCommon.formatDate(run.startedAt),
        run.workerCount,
        run.successfulTransactions,
        displayNumber(run.measuredElapsedMilliseconds / 1000, 3),
        displayNumber(run.successfulTransactionsPerSecond, 3),
        displayNumber(run.averageLatencyMilliseconds, 3),
        displayNumber(run.p50LatencyMilliseconds, 3),
        displayNumber(run.p95LatencyMilliseconds, 3),
        displayNumber(run.p99LatencyMilliseconds, 3),
        displayNumber(run.speedup, 3),
        run.parallelEfficiencyPercent === null
          ? "Not available" : displayNumber(run.parallelEfficiencyPercent, 3) + "%",
        run.peakThreadsAwaitingConnection,
        run.additionalRowLockWaits,
        run.additionalRowLockWaitTimeMilliseconds
      ].forEach(function (value) { addTableCell(row, value); });
      tbody.appendChild(row);
    });

    drawChart("chart-throughput", runs,
      [{ key: "tps", label: "Successful transactions / second", color: "#1f63a4" }],
      function (run) { return { tps: run.successfulTransactionsPerSecond }; },
      "Successful transactions per second by worker count",
      function (value) { return displayNumber(value, 3) + " TPS"; });
    drawChart("chart-elapsed", runs,
      [{ key: "seconds", label: "Elapsed seconds", color: "#176b43" }],
      function (run) { return { seconds: run.measuredElapsedMilliseconds / 1000 }; },
      "Measured execution time in seconds by worker count",
      function (value) { return displayNumber(value, 3) + " s"; });
    drawChart("chart-latency", runs, [
      { key: "average", label: "Average", color: "#1f63a4" },
      { key: "p50", label: "P50", color: "#176b43" },
      { key: "p95", label: "P95", color: "#d18b16" },
      { key: "p99", label: "P99", color: "#a12b2b" }
    ], function (run) {
      return {
        average: run.averageLatencyMilliseconds,
        p50: run.p50LatencyMilliseconds,
        p95: run.p95LatencyMilliseconds,
        p99: run.p99LatencyMilliseconds
      };
    }, "End-to-end average and percentile latency in milliseconds",
    function (value) { return displayNumber(value, 3) + " ms"; });
    drawChart("chart-speedup", runs,
      [{ key: "speedup", label: "Speedup", color: "#7b4da1" }],
      function (run) { return { speedup: run.speedup }; },
      "Speedup relative to the one-worker baseline",
      function (value) { return displayNumber(value, 3) + "x"; });
    drawChart("chart-efficiency", runs,
      [{ key: "efficiency", label: "Parallel efficiency", color: "#176b43" }],
      function (run) { return { efficiency: run.parallelEfficiencyPercent }; },
      "Parallel efficiency as a percentage",
      function (value) { return displayNumber(value, 3) + "%"; });
    drawChart("chart-connection-waiters", runs,
      [{ key: "waiters", label: "Peak threads awaiting connection", color: "#d18b16" }],
      function (run) { return { waiters: run.peakThreadsAwaitingConnection }; },
      "Peak sampled threads awaiting a database connection",
      function (value) { return numberFormat.format(value); });
    drawChart("chart-row-lock-waits", runs,
      [{ key: "waits", label: "Additional InnoDB row-lock waits", color: "#a12b2b" }],
      function (run) { return { waits: run.additionalRowLockWaits }; },
      "Additional database-wide InnoDB row-lock waits",
      function (value) { return numberFormat.format(value); });
    drawChart("chart-row-lock-time", runs,
      [{ key: "waitTime", label: "Accumulated wait time", color: "#7b4da1" }],
      function (run) { return { waitTime: run.additionalRowLockWaitTimeMilliseconds }; },
      "Additional database-wide InnoDB row-lock wait time in milliseconds",
      function (value) { return numberFormat.format(value) + " ms"; });
    renderInterpretation(runs);
    document.getElementById("performance-content").hidden = false;
  }

  async function loadDashboard() {
    const loading = document.getElementById("performance-loading");
    const alert = document.getElementById("performance-alert");
    BankingCommon.clearAlert(alert);
    BankingCommon.setLoading(loading, true);
    try {
      const data = await BankingApi.getBenchmarkDashboard();
      if (!data || !Array.isArray(data.runs) || data.runs.length === 0) {
        throw new Error("No comparable verified benchmark runs are available.");
      }
      renderDashboard(data);
    } catch (error) {
      BankingCommon.showAlert(alert,
        "Historical benchmark evidence could not be loaded. Build from a complete repository checkout and check the packaged evidence file.",
        "error");
    } finally {
      BankingCommon.setLoading(loading, false);
    }
  }

  BankingCommon.checkConnectivity();
  loadDashboard();
})();
