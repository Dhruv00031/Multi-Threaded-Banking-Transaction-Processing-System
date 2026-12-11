(function () {
  "use strict";
  const form = document.getElementById("transaction-form");
  const input = document.getElementById("transaction-id");
  const submit = document.getElementById("transaction-submit");
  const loading = document.getElementById("transaction-loading");
  const alert = document.getElementById("transaction-alert");
  const result = document.getElementById("transaction-result");

  function renderTransaction(transaction) {
    result.textContent = "";
    const table = document.createElement("table");
    table.className = "data-table";
    const tbody = document.createElement("tbody");
    [
      ["Transaction ID", transaction.transactionId],
      ["Transaction type", transaction.transactionType],
      ["Amount", BankingCommon.formatCurrency(transaction.amount)],
      ["Source account ID", transaction.sourceAccountId],
      ["Destination account ID", transaction.destinationAccountId],
      ["Status", null],
      ["Description", transaction.description],
      ["Creation timestamp", BankingCommon.formatDate(transaction.createdAt)]
    ].forEach(function (row) {
      const tr = document.createElement("tr");
      const th = document.createElement("th");
      const td = document.createElement("td");
      th.textContent = row[0];
      if (row[0] === "Status") td.appendChild(BankingCommon.statusBadge(transaction.status));
      else td.textContent = row[1] || "Not available";
      tr.append(th, td);
      tbody.appendChild(tr);
    });
    table.appendChild(tbody);
    result.appendChild(table);
  }

  form.addEventListener("submit", async function (event) {
    event.preventDefault();
    const id = input.value.trim();
    BankingValidation.setFieldError(input, "");
    result.textContent = "";
    BankingCommon.clearAlert(alert);
    if (!BankingValidation.required(id)) {
      BankingValidation.setFieldError(input, "Transaction ID is required.");
      input.focus();
      return;
    }
    if (!BankingValidation.maxLength(id, 64)) {
      BankingValidation.setFieldError(input, "Transaction ID must be 64 characters or fewer.");
      input.focus();
      return;
    }
    submit.disabled = true;
    BankingCommon.setLoading(loading, true);
    try {
      renderTransaction(await BankingApi.getTransaction(id));
    } catch (error) {
      BankingCommon.showAlert(alert, error.status === 404 ? "Transaction not found. Verify the transaction ID." : error.message, "error");
    } finally {
      BankingCommon.setLoading(loading, false);
      submit.disabled = false;
    }
  });
  BankingCommon.checkConnectivity();
})();
