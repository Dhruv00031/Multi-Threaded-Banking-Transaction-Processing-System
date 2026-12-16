(function () {
  "use strict";
  const refreshButton = document.getElementById("monitor-refresh");
  const autoCheck = document.getElementById("monitor-auto");
  const loading = document.getElementById("monitor-loading");
  const alert = document.getElementById("monitor-alert");
  const table = document.getElementById("monitor-table");
  const lastRefresh = document.getElementById("monitor-last-refresh");
  const workerProgress = document.getElementById("worker-progress");
  const queueProgress = document.getElementById("queue-progress");
  const workerUtilization = document.getElementById("worker-utilization");
  const queueUtilization = document.getElementById("queue-utilization");
  let refreshInProgress = false;
  let timer = null;

  function addRow(label, value) {
    const tr = document.createElement("tr");
    const th = document.createElement("th");
    const td = document.createElement("td");
    th.textContent = label;
    td.textContent = String(value);
    tr.append(th, td);
    table.appendChild(tr);
  }

  function setProgress(element, labelElement, value) {
    const safe = Math.max(0, Math.min(100, value));
    element.style.width = safe.toFixed(1) + "%";
    element.className = "progress-bar" + (safe >= 90 ? " high" : "");
    labelElement.textContent = safe.toFixed(1) + "%";
  }

  async function refresh() {
    if (refreshInProgress) return;
    refreshInProgress = true;
    BankingCommon.setLoading(loading, true);
    try {
      const stats = await BankingApi.getExecutorStats();
      table.textContent = "";
      addRow("Configured workers", stats.configuredWorkerCount);
      addRow("Current pool size", stats.currentPoolSize);
      addRow("Active workers", stats.activeWorkerCount);
      addRow("Queue size", stats.queueSize);
      addRow("Queue capacity", stats.queueCapacity);
      addRow("Submitted tasks", stats.submittedTaskCount);
      addRow("Completed tasks", stats.completedTaskCount);
      addRow("Rejected tasks", stats.rejectedTaskCount);
      const workerPercent = stats.configuredWorkerCount > 0
        ? (stats.activeWorkerCount / stats.configuredWorkerCount) * 100 : 0;
      const queuePercent = stats.queueCapacity > 0
        ? (stats.queueSize / stats.queueCapacity) * 100 : 0;
      setProgress(workerProgress, workerUtilization, workerPercent);
      setProgress(queueProgress, queueUtilization, queuePercent);
      lastRefresh.textContent = new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "medium" }).format(new Date());
      BankingCommon.clearAlert(alert);
      BankingCommon.setConnectivity(true);
    } catch (error) {
      BankingCommon.showAlert(alert, "Monitoring data is unavailable: " + error.message, "error");
      BankingCommon.setConnectivity(false);
    } finally {
      BankingCommon.setLoading(loading, false);
      refreshInProgress = false;
    }
  }

  function syncTimer() {
    if (timer) window.clearInterval(timer);
    timer = null;
    if (autoCheck.checked && !document.hidden) timer = window.setInterval(refresh, 3000);
  }

  refreshButton.addEventListener("click", refresh);
  autoCheck.addEventListener("change", syncTimer);
  document.addEventListener("visibilitychange", syncTimer);
  window.addEventListener("pagehide", function () { if (timer) window.clearInterval(timer); timer = null; });
  refresh();
  syncTimer();
})();
