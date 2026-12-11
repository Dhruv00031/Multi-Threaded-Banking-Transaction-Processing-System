(function () {
  "use strict";
  const form = document.getElementById("account-form");
  const input = document.getElementById("account-id");
  const submit = document.getElementById("account-submit");
  const loading = document.getElementById("account-loading");
  const alert = document.getElementById("account-alert");
  const result = document.getElementById("account-result");

  function renderAccount(account) {
    result.textContent = "";
    const table = document.createElement("table");
    table.className = "data-table";
    const tbody = document.createElement("tbody");
    const rows = [
      ["Account ID", account.accountId],
      ["Customer ID", account.customerId],
      ["Account type", account.accountType],
      ["Available balance", BankingCommon.formatCurrency(account.balance)],
      ["Account status", account.status],
      ["Creation date", BankingCommon.formatDate(account.createdAt)]
    ];
    rows.forEach(function (row) {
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

  form.addEventListener("submit", async function (event) {
    event.preventDefault();
    const id = input.value.trim();
    BankingValidation.setFieldError(input, "");
    result.textContent = "";
    BankingCommon.clearAlert(alert);
    if (!BankingValidation.required(id)) {
      BankingValidation.setFieldError(input, "Account ID is required.");
      input.focus();
      return;
    }
    if (!BankingValidation.maxLength(id, 36)) {
      BankingValidation.setFieldError(input, "Account ID must be 36 characters or fewer.");
      input.focus();
      return;
    }
    submit.disabled = true;
    BankingCommon.setLoading(loading, true);
    try {
      const account = await BankingApi.getAccount(id);
      renderAccount(account);
    } catch (error) {
      const message = error.status === 404 ? "Account not found. Verify the account ID." : error.message;
      BankingCommon.showAlert(alert, message, "error");
    } finally {
      BankingCommon.setLoading(loading, false);
      submit.disabled = false;
    }
  });
  BankingCommon.checkConnectivity();
})();
