(function () {
  "use strict";
  const form = document.getElementById("customer-form");
  const input = document.getElementById("customer-id");
  const submit = document.getElementById("customer-submit");
  const loading = document.getElementById("customer-loading");
  const alert = document.getElementById("customer-alert");
  const result = document.getElementById("customer-result");

  function renderCustomer(customer) {
    result.textContent = "";
    const table = document.createElement("table");
    table.className = "data-table";
    const tbody = document.createElement("tbody");
    [
      ["Customer ID", customer.customerId],
      ["Full name", customer.fullName],
      ["Email", customer.email],
      ["Phone number", customer.phone],
      ["Creation date", BankingCommon.formatDate(customer.createdAt)]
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

  form.addEventListener("submit", async function (event) {
    event.preventDefault();
    const id = input.value.trim();
    BankingValidation.setFieldError(input, "");
    result.textContent = "";
    BankingCommon.clearAlert(alert);
    if (!BankingValidation.required(id)) {
      BankingValidation.setFieldError(input, "Customer ID is required.");
      input.focus();
      return;
    }
    if (!BankingValidation.maxLength(id, 36)) {
      BankingValidation.setFieldError(input, "Customer ID must be 36 characters or fewer.");
      input.focus();
      return;
    }
    submit.disabled = true;
    BankingCommon.setLoading(loading, true);
    try {
      const customer = await BankingApi.getCustomer(id);
      renderCustomer(customer);
    } catch (error) {
      const message = error.status === 404 ? "Customer not found. Verify the customer ID." : error.message;
      BankingCommon.showAlert(alert, message, "error");
    } finally {
      BankingCommon.setLoading(loading, false);
      submit.disabled = false;
    }
  });
  BankingCommon.checkConnectivity();
})();
