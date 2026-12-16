(function () {
  "use strict";
  const form = document.getElementById("quick-account-form");
  const input = document.getElementById("quick-account-id");
  const loading = document.getElementById("quick-account-loading");
  const result = document.getElementById("quick-account-result");
  const alert = document.getElementById("dashboard-alert");
  let refreshInProgress = false;

  function renderQuickAccount(account) {
    result.textContent = "";
    const table = document.createElement("table");
    table.className = "data-table";
    const tbody = document.createElement("tbody");
    [
      ["Account ID", account.accountId],
      ["Customer ID", account.customerId],
      ["Available balance", BankingCommon.formatCurrency(account.balance)],
      ["Account status", account.status]
    ].forEach(function (row) {
      const tr = document.createElement("tr");
      const th = document.createElement("th");
      const td = document.createElement("td");
      th.textContent = row[0];
      td.textContent = row[1] || "Not available";
      tr.append(th, td);
      tbody.appendChild(tr);
    });
    table.appendChild(tbody);
    result.appendChild(table);
  }

  async function refreshStats() {
    if (refreshInProgress) return;
    refreshInProgress = true;
    try {
      const stats = await BankingApi.getExecutorStats();
      BankingCommon.setText(document, "stat-workers", stats.configuredWorkerCount);
      BankingCommon.setText(document, "stat-active", stats.activeWorkerCount);
      BankingCommon.setText(document, "stat-queue", stats.queueSize);
      BankingCommon.setText(document, "stat-completed", stats.completedTaskCount);
      BankingCommon.setText(document, "stat-rejected", stats.rejectedTaskCount);
      const utilization = stats.queueCapacity > 0
        ? ((stats.queueSize / stats.queueCapacity) * 100).toFixed(1) + "%"
        : "0.0%";
      BankingCommon.setText(document, "stat-utilization", utilization);
      BankingCommon.setConnectivity(true);
      BankingCommon.clearAlert(alert);
    } catch (error) {
      BankingCommon.setConnectivity(false);
      BankingCommon.showAlert(alert, error.message, "error");
    } finally {
      refreshInProgress = false;
    }
  }

  form.addEventListener("submit", async function (event) {
    event.preventDefault();
    const id = input.value.trim();
    BankingValidation.setFieldError(input, "");
    result.textContent = "";
    if (!BankingValidation.required(id)) {
      BankingValidation.setFieldError(input, "Account ID is required.");
      input.focus();
      return;
    }
    BankingCommon.setLoading(loading, true);
    const button = form.querySelector("button");
    button.disabled = true;
    try {
      renderQuickAccount(await BankingApi.getAccount(id));
    } catch (error) {
      BankingCommon.showAlert(alert, error.status === 404 ? "Account not found." : error.message, "error");
    } finally {
      BankingCommon.setLoading(loading, false);
      button.disabled = false;
    }
  });

  let timer = null;
  function syncTimer() {
    if (timer) window.clearInterval(timer);
    timer = document.hidden ? null : window.setInterval(refreshStats, 5000);
  }
  refreshStats();
  syncTimer();
  document.addEventListener("visibilitychange", syncTimer);
  window.addEventListener("pagehide", function () {
    if (timer) window.clearInterval(timer);
    timer = null;
  });
})();
