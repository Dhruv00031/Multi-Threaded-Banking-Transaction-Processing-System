(function () {
  "use strict";

  const alert = document.getElementById("portal-alert");
  const accountSelect = document.getElementById("source-account");
  let accounts = [];

  function showError(message) {
    alert.textContent = message;
    alert.className = "alert show";
  }

  function formatCurrency(value) {
    return new Intl.NumberFormat("en-IN", {
      style: "currency", currency: "INR", minimumFractionDigits: 2
    }).format(Number(value));
  }

  function cell(row, value) {
    const item = document.createElement("td");
    item.textContent = value === null || value === undefined ? "" : String(value);
    row.appendChild(item);
  }

  function transactionId() {
    return "TXN-" + (window.crypto && window.crypto.randomUUID
      ? window.crypto.randomUUID()
      : Date.now() + "-" + Math.random().toString(36).slice(2, 12));
  }

  async function loadDashboard() {
    try {
      const results = await Promise.all([
        window.BankingApi.getCustomerProfile(),
        window.BankingApi.getCustomerAccounts(),
        window.BankingApi.getCustomerTransactions(0, 20)
      ]);
      const profile = results[0];
      accounts = results[1];
      document.getElementById("customer-name").textContent = profile.fullName;
      renderAccounts(accounts);
      renderTransactions(results[2].content);
    } catch (error) {
      showError("Your banking information could not be loaded. Please sign in again.");
    }
  }

  function renderAccounts(items) {
    const root = document.getElementById("accounts");
    root.replaceChildren();
    accountSelect.replaceChildren();
    items.forEach(function (account) {
      const card = document.createElement("article");
      card.className = "panel";
      const title = document.createElement("h3");
      title.textContent = account.accountType + " account";
      const id = document.createElement("p");
      id.textContent = "Account: " + account.accountId;
      const balance = document.createElement("p");
      balance.textContent = "Available balance: " + formatCurrency(account.balance);
      const status = document.createElement("p");
      status.textContent = "Status: " + account.status;
      card.append(title, id, balance, status);
      root.appendChild(card);
      if (account.status === "ACTIVE") {
        const option = document.createElement("option");
        option.value = account.accountId;
        option.textContent = account.accountId + " (" + account.accountType + ")";
        accountSelect.appendChild(option);
      }
    });
    if (!items.length) root.textContent = "No linked accounts were found.";
  }

  function renderTransactions(items) {
    const root = document.getElementById("transactions");
    root.replaceChildren();
    items.forEach(function (transaction) {
      const row = document.createElement("tr");
      cell(row, transaction.transactionId);
      cell(row, transaction.transactionType);
      cell(row, formatCurrency(transaction.amount));
      cell(row, transaction.status);
      cell(row, new Date(transaction.createdAt).toLocaleString());
      root.appendChild(row);
    });
    if (!items.length) {
      const row = document.createElement("tr");
      const empty = document.createElement("td");
      empty.colSpan = 5;
      empty.textContent = "No transactions to display.";
      row.appendChild(empty);
      root.appendChild(row);
    }
  }

  document.getElementById("transfer-form").addEventListener("submit", async function (event) {
    event.preventDefault();
    const button = document.getElementById("transfer-submit");
    if (!accounts.some(function (item) {
      return item.accountId === accountSelect.value && item.status === "ACTIVE";
    })) {
      showError("Select one of your active source accounts.");
      return;
    }
    button.disabled = true;
    try {
      await window.BankingApi.customerTransfer({
        transactionId: transactionId(),
        sourceAccountId: accountSelect.value,
        destinationAccountId: document.getElementById("destination-account").value.trim(),
        amount: Number(document.getElementById("transfer-amount").value)
      });
      alert.textContent = "Transfer processed.";
      alert.className = "alert show success";
      await loadDashboard();
      event.target.reset();
    } catch (error) {
      showError(error.message || "Transfer could not be completed.");
    } finally {
      button.disabled = false;
    }
  });

  document.getElementById("logout").addEventListener("click", async function (event) {
    const button = event.currentTarget;
    button.disabled = true;
    try {
      await window.BankingApi.logout();
      window.location.replace("/login.html");
    } catch (error) {
      showError("Logout could not be completed. Please try again.");
      button.disabled = false;
    }
  });

  loadDashboard();
})();
