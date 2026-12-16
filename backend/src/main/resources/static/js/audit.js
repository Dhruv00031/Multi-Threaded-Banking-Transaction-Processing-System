(function () {
  "use strict";

  const pageSize = 20;
  const auditState = { page: 0, pageCount: 0, transactionId: "", eventType: "" };
  const attemptState = { page: 0, pageCount: 0, transactionId: "", operation: "", outcome: "" };

  function renderTable(container, headers, rows, emptyMessage) {
    container.replaceChildren();
    if (!rows.length) {
      const empty = document.createElement("p");
      empty.className = "empty-state";
      empty.textContent = emptyMessage;
      container.appendChild(empty);
      return;
    }
    const table = document.createElement("table");
    table.className = "data-table";
    const thead = document.createElement("thead");
    const headerRow = document.createElement("tr");
    headers.forEach(function (header) {
      const th = document.createElement("th");
      th.scope = "col";
      th.textContent = header;
      headerRow.appendChild(th);
    });
    thead.appendChild(headerRow);
    const tbody = document.createElement("tbody");
    rows.forEach(function (values) {
      const row = document.createElement("tr");
      values.forEach(function (value) {
        const cell = document.createElement("td");
        cell.textContent = value === null || value === undefined || value === ""
          ? "Not available" : String(value);
        row.appendChild(cell);
      });
      tbody.appendChild(row);
    });
    table.append(thead, tbody);
    container.appendChild(table);
  }

  function loading(name, active) {
    BankingCommon.clearAlert(document.getElementById(name + "-alert"));
    BankingCommon.setLoading(document.getElementById(name + "-loading"), active);
  }

  function failure(name, error) {
    BankingCommon.showAlert(document.getElementById(name + "-alert"),
      "Records could not be loaded. " + (error.message || "Please try again."), "error");
  }

  function updatePage(name, state, totalElements) {
    document.getElementById(name + "-page-info").textContent = state.pageCount === 0
      ? "No pages · 0 records"
      : "Page " + (state.page + 1) + " of " + state.pageCount
        + " · " + totalElements + " records";
    document.getElementById(name + "-previous").disabled = state.page <= 0;
    document.getElementById(name + "-next").disabled =
      state.pageCount === 0 || state.page + 1 >= state.pageCount;
  }

  function auditParameters() {
    return {
      transactionId: auditState.transactionId,
      eventType: auditState.eventType,
      page: auditState.page,
      size: pageSize
    };
  }

  async function loadAudit() {
    loading("audit", true);
    try {
      const response = await BankingApi.getAdminAudit(auditParameters());
      auditState.pageCount = response.totalPages;
      renderTable(document.getElementById("audit-table"),
        ["Audit ID", "Transaction reference", "Event", "Worker thread", "Duration (ms)", "Timestamp"],
        response.content.map(function (row) {
          return [row.auditId, row.transactionId, row.eventType, row.threadName,
            row.durationMs, BankingCommon.formatDate(row.eventTimestamp)];
        }),
        "No audit records match the selected filters.");
      updatePage("audit", auditState, response.totalElements);
    } catch (error) {
      failure("audit", error);
    } finally {
      loading("audit", false);
    }
  }

  function attemptParameters() {
    return {
      transactionId: attemptState.transactionId,
      operation: attemptState.operation,
      outcome: attemptState.outcome,
      page: attemptState.page,
      size: pageSize
    };
  }

  async function loadAttempts() {
    loading("attempt", true);
    try {
      const response = await BankingApi.getAdminAttempts(attemptParameters());
      attemptState.pageCount = response.totalPages;
      renderTable(document.getElementById("attempt-table"),
        ["Attempt ID", "Transaction reference", "Operation", "Outcome", "Category", "Safe reason", "Source account", "Destination account", "Worker thread", "Duration (ms)", "Timestamp"],
        response.content.map(function (row) {
          return [row.attemptId, row.transactionId, row.operation, row.outcome, row.errorCategory,
            row.safeFailureReason, row.sourceAccountId, row.destinationAccountId, row.threadName,
            row.durationMs, BankingCommon.formatDate(row.createdAt)];
        }),
        "No attempts match the selected filters.");
      updatePage("attempt", attemptState, response.totalElements);
    } catch (error) {
      failure("attempt", error);
    } finally {
      loading("attempt", false);
    }
  }

  function validId(value) {
    return value.length <= 64;
  }

  document.getElementById("audit-form").addEventListener("submit", function (event) {
    event.preventDefault();
    const id = document.getElementById("audit-transaction").value.trim();
    const eventType = document.getElementById("audit-event").value.trim();
    if (!validId(id) || eventType.length > 40) {
      failure("audit", { message: "Transaction reference and event type exceed supported lengths." });
      return;
    }
    auditState.transactionId = id;
    auditState.eventType = eventType;
    auditState.page = 0;
    loadAudit();
  });
  document.getElementById("audit-refresh").addEventListener("click", loadAudit);
  document.getElementById("audit-previous").addEventListener("click", function () {
    if (auditState.page > 0) { auditState.page -= 1; loadAudit(); }
  });
  document.getElementById("audit-next").addEventListener("click", function () {
    if (auditState.page + 1 < auditState.pageCount) { auditState.page += 1; loadAudit(); }
  });
  document.getElementById("attempt-form").addEventListener("submit", function (event) {
    event.preventDefault();
    const id = document.getElementById("attempt-transaction").value.trim();
    if (!validId(id)) {
      failure("attempt", { message: "Transaction reference exceeds 64 characters." });
      return;
    }
    attemptState.transactionId = id;
    attemptState.operation = document.getElementById("attempt-operation").value;
    attemptState.outcome = document.getElementById("attempt-outcome").value;
    attemptState.page = 0;
    loadAttempts();
  });
  document.getElementById("attempt-refresh").addEventListener("click", loadAttempts);
  document.getElementById("attempt-previous").addEventListener("click", function () {
    if (attemptState.page > 0) { attemptState.page -= 1; loadAttempts(); }
  });
  document.getElementById("attempt-next").addEventListener("click", function () {
    if (attemptState.page + 1 < attemptState.pageCount) { attemptState.page += 1; loadAttempts(); }
  });

  BankingCommon.checkConnectivity();
  loadAudit();
  loadAttempts();
})();
