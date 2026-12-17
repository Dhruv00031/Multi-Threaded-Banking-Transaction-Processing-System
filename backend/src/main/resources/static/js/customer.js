(function () {
  "use strict";

  const alert = document.getElementById("portal-alert");
  const sourceAccount = document.getElementById("source-account");
  const transferForm = document.getElementById("transfer-form");
  const referenceInput = document.getElementById("transaction-reference");
  const review = document.getElementById("transfer-review");
  const reviewLines = document.getElementById("transfer-review-lines");
  const result = document.getElementById("transfer-result");
  const resultLines = document.getElementById("transfer-result-lines");
  const customerState = { profile: null, accounts: [], historyPage: 0, history: null, pendingTransfer: null };
  let pageIsActive = true;

  function showMessage(message, type) {
    alert.textContent = message;
    alert.className = "alert show " + (type || "error");
  }

  function clearMessage() {
    alert.textContent = "";
    alert.className = "alert";
  }

  function addText(parent, tagName, className, value) {
    const element = document.createElement(tagName);
    if (className) element.className = className;
    element.textContent = value === null || value === undefined || value === ""
      ? "Not available"
      : String(value);
    parent.appendChild(element);
    return element;
  }

  function centsFromDecimal(value) {
    const text = String(value);
    const match = /^(-?)(\d+)(?:\.(\d{1,2}))?$/.exec(text);
    if (!match) throw new Error("The server returned an invalid account balance.");
    const amount = BigInt(match[2]) * 100n + BigInt((match[3] || "").padEnd(2, "0") || "0");
    return match[1] === "-" ? -amount : amount;
  }

  function currencyFromCents(cents) {
    const negative = cents < 0n;
    const absolute = negative ? -cents : cents;
    const rupees = absolute / 100n;
    const fraction = String(absolute % 100n).padStart(2, "0");
    const parts = new Intl.NumberFormat("en-IN", {
      style: "currency",
      currency: "INR",
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    }).formatToParts(0);
    const currency = parts.filter(function (part) {
      return part.type === "currency" || part.type === "literal";
    }).map(function (part) { return part.value; }).join("");
    const grouped = new Intl.NumberFormat("en-IN", { maximumFractionDigits: 0 }).format(rupees);
    return (negative ? "-" : "") + currency + grouped + "." + fraction;
  }

  function formatCurrency(value) {
    return currencyFromCents(centsFromDecimal(value));
  }

  function formatDate(value) {
    if (!value) return "Not available";
    const parsed = new Date(value);
    if (Number.isNaN(parsed.getTime())) return String(value);
    return new Intl.DateTimeFormat("en-IN", {
      dateStyle: "medium",
      timeStyle: "short"
    }).format(parsed);
  }

  function createTransactionId() {
    return window.BankingCommon.uniqueTransactionId();
  }

  function appendDefinition(parent, label, value, className) {
    const row = document.createElement("div");
    if (className) row.className = className;
    addText(row, "dt", "", label);
    addText(row, "dd", "", value);
    parent.appendChild(row);
  }

  function renderAccountCard(account, target) {
    const card = document.createElement("article");
    card.className = "account-card";
    const header = document.createElement("div");
    header.className = "account-card-header";
    addText(header, "h3", "", account.accountType + " account");
    const badge = addText(header, "span", "status-badge " + String(account.status).toLowerCase(), account.status);
    badge.setAttribute("aria-label", "Account status: " + account.status);
    card.appendChild(header);
    addText(card, "p", "account-number", account.accountId);
    addText(card, "p", "account-balance", formatCurrency(account.balance));
    addText(card, "span", "small-text", "Current balance");
    target.appendChild(card);
  }

  function renderAccounts(accounts) {
    const overview = document.getElementById("overview-accounts");
    const allAccounts = document.getElementById("all-accounts");
    overview.replaceChildren();
    allAccounts.replaceChildren();
    accounts.forEach(function (account, index) {
      if (index < 2) renderAccountCard(account, overview);
      renderAccountCard(account, allAccounts);
    });

    document.getElementById("account-count").textContent = String(accounts.length);
    const total = accounts.reduce(function (sum, account) {
      return sum + centsFromDecimal(account.balance);
    }, 0n);
    document.getElementById("total-balance").textContent = currencyFromCents(total);

    sourceAccount.replaceChildren();
    accounts.filter(function (account) {
      return String(account.status).toUpperCase() === "ACTIVE";
    }).forEach(function (account) {
      const option = document.createElement("option");
      option.value = account.accountId;
      option.textContent = account.accountId + " - " + account.accountType;
      sourceAccount.appendChild(option);
    });

    if (!accounts.length) {
      addText(overview, "p", "empty-state", "No accounts are currently linked to your profile.");
      addText(allAccounts, "p", "empty-state", "No accounts are currently linked to your profile.");
    }
    if (!sourceAccount.options.length) {
      const option = document.createElement("option");
      option.value = "";
      option.textContent = "No active accounts available";
      sourceAccount.appendChild(option);
      sourceAccount.disabled = true;
      document.getElementById("transfer-review-button").disabled = true;
    }
    updateSelectedBalance();
  }

  function updateSelectedBalance() {
    const account = customerState.accounts.find(function (item) {
      return item.accountId === sourceAccount.value;
    });
    const balance = account ? formatCurrency(account.balance) : "Not available";
    document.getElementById("source-balance").textContent = account
      ? "Available balance: " + balance
      : "Choose an active account.";
    document.getElementById("selected-balance").textContent = balance;
  }

  function renderTransactionRow(transaction, target) {
    const row = document.createElement("tr");
    addText(row, "td", "transaction-reference-cell", transaction.transactionId);
    addText(row, "td", "", transaction.transactionType);
    addText(row, "td", "currency", formatCurrency(transaction.amount));
    const status = document.createElement("td");
    status.appendChild(window.BankingCommon.statusBadge(transaction.status));
    row.appendChild(status);
    addText(row, "td", "", formatDate(transaction.createdAt));
    target.appendChild(row);
  }

  function renderRecentTransactions(items) {
    const target = document.getElementById("recent-transactions");
    target.replaceChildren();
    items.slice(0, 5).forEach(function (transaction) {
      const row = document.createElement("article");
      row.className = "activity-item";
      const detail = document.createElement("div");
      addText(detail, "strong", "", transaction.transactionType);
      addText(detail, "span", "small-text", formatDate(transaction.createdAt));
      row.appendChild(detail);
      const value = document.createElement("div");
      addText(value, "strong", "currency", formatCurrency(transaction.amount));
      const badge = window.BankingCommon.statusBadge(transaction.status);
      value.appendChild(badge);
      row.appendChild(value);
      target.appendChild(row);
    });
    if (!items.length) addText(target, "p", "empty-state", "No transactions to display yet.");
  }

  function renderHistory(pageData) {
    const rows = document.getElementById("history-rows");
    rows.replaceChildren();
    pageData.content.forEach(function (transaction) {
      renderTransactionRow(transaction, rows);
    });
    if (!pageData.content.length) {
      const row = document.createElement("tr");
      const empty = addText(row, "td", "empty-state", "No transactions were found for this page.");
      empty.colSpan = 5;
      rows.appendChild(row);
    }
    const pageCount = Math.max(pageData.totalPages, 1);
    document.getElementById("history-page").textContent =
      "Page " + (pageData.page + 1) + " of " + pageCount + " · " + pageData.totalElements + " transactions";
    document.getElementById("history-previous").disabled = pageData.page <= 0;
    document.getElementById("history-next").disabled =
      pageData.totalPages === 0 || pageData.page + 1 >= pageData.totalPages;
    document.getElementById("history-status").textContent =
      pageData.totalElements === 0 ? "No transaction history is available." : "Transactions are ordered newest first.";
  }

  function renderProfile(profile) {
    const details = document.getElementById("profile-details");
    details.replaceChildren();
    appendDefinition(details, "Full name", profile.fullName);
    appendDefinition(details, "Customer ID", profile.customerId);
    appendDefinition(details, "Email", profile.email);
    appendDefinition(details, "Phone number", profile.phone);
  }

  async function loadProfileAndAccounts() {
    const values = await Promise.all([
      window.BankingApi.getCustomerProfile(),
      window.BankingApi.getCustomerAccounts()
    ]);
    customerState.profile = values[0];
    customerState.accounts = values[1];
    document.getElementById("customer-name").textContent = values[0].fullName;
    document.getElementById("greeting").textContent = "Welcome, " + values[0].fullName;
    renderAccounts(values[1]);
    renderProfile(values[0]);
  }

  async function loadHistory(page) {
    const status = document.getElementById("history-status");
    const refresh = document.getElementById("history-refresh");
    status.textContent = "Loading transactions...";
    refresh.disabled = true;
    try {
      const data = await window.BankingApi.getCustomerTransactions(page, 20);
      customerState.historyPage = data.page;
      customerState.history = data;
      renderHistory(data);
      if (page === 0) renderRecentTransactions(data.content);
    } catch (error) {
      status.textContent = error.message || "Transaction history could not be loaded.";
      throw error;
    } finally {
      refresh.disabled = false;
    }
  }

  async function loadPortal() {
    try {
      await Promise.all([loadProfileAndAccounts(), loadHistory(0)]);
      window.BankingCommon.setConnectivity(true);
    } catch (error) {
      window.BankingCommon.setConnectivity(false);
      showMessage(error.message || "Your banking information could not be loaded.");
    }
  }

  function selectSection(sectionName, focusTab) {
    document.querySelectorAll(".customer-nav-link").forEach(function (tab) {
      const selected = tab.dataset.section === sectionName;
      tab.classList.toggle("active", selected);
      tab.setAttribute("aria-selected", String(selected));
      tab.tabIndex = selected ? 0 : -1;
      if (selected && focusTab) tab.focus();
    });
    document.querySelectorAll(".customer-section").forEach(function (section) {
      section.hidden = section.id !== "section-" + sectionName;
    });
    if (sectionName === "history") refreshHistory();
  }

  document.querySelectorAll(".customer-nav-link").forEach(function (tab, index, tabs) {
    tab.addEventListener("click", function () { selectSection(tab.dataset.section, false); });
    tab.addEventListener("keydown", function (event) {
      if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
      event.preventDefault();
      const offset = event.key === "ArrowRight" ? 1 : -1;
      const next = tabs[(index + offset + tabs.length) % tabs.length];
      selectSection(next.dataset.section, true);
    });
  });
  document.querySelectorAll(".customer-section-action").forEach(function (button) {
    button.addEventListener("click", function () { selectSection(button.dataset.openSection, false); });
  });

  async function refreshHistory() {
    try {
      await loadHistory(customerState.historyPage);
    } catch (error) {
      document.getElementById("history-status").textContent = error.message || "Transaction history could not be loaded.";
    }
  }

  sourceAccount.addEventListener("change", updateSelectedBalance);
  document.getElementById("history-refresh").addEventListener("click", refreshHistory);
  document.getElementById("history-previous").addEventListener("click", function () {
    if (customerState.historyPage > 0) loadHistory(customerState.historyPage - 1).catch(refreshHistoryError);
  });
  document.getElementById("history-next").addEventListener("click", function () {
    const data = customerState.history;
    if (data && customerState.historyPage + 1 < data.totalPages) {
      loadHistory(customerState.historyPage + 1).catch(refreshHistoryError);
    }
  });

  function refreshHistoryError(error) {
    document.getElementById("history-status").textContent =
      error.message || "Transaction history could not be loaded.";
  }

  function amountInCents(value) {
    const text = String(value).trim();
    const match = /^(0|[1-9]\d{0,16})(?:\.(\d{1,2}))?$/.exec(text);
    if (!match) return null;
    const cents = BigInt(match[1]) * 100n + BigInt((match[2] || "").padEnd(2, "0") || "0");
    return cents > 0n ? cents : null;
  }

  function addReviewLine(label, value) {
    appendDefinition(reviewLines, label, value, "review-line");
  }

  function showTransferReview(event) {
    event.preventDefault();
    clearMessage();
    result.hidden = true;
    ["destination-error", "amount-error", "description-error"].forEach(function (id) {
      document.getElementById(id).textContent = "";
    });

    const sourceId = sourceAccount.value;
    const destinationId = document.getElementById("destination-account").value.trim();
    const amountText = document.getElementById("transfer-amount").value.trim();
    const description = document.getElementById("transfer-description").value.trim();
    const cents = amountInCents(amountText);
    let valid = true;

    if (!sourceId) {
      showMessage("Select one of your active source accounts.");
      valid = false;
    }
    if (!destinationId || destinationId.length > 36) {
      document.getElementById("destination-error").textContent = "Enter a destination account ID of 1 to 36 characters.";
      valid = false;
    } else if (destinationId === sourceId) {
      document.getElementById("destination-error").textContent = "Source and destination accounts must be different.";
      valid = false;
    }
    if (cents === null) {
      document.getElementById("amount-error").textContent =
        "Enter a positive amount with up to 17 whole-number digits and 2 decimal places.";
      valid = false;
    }
    if (description.length > 255) {
      document.getElementById("description-error").textContent = "Description must be 255 characters or fewer.";
      valid = false;
    }
    if (!valid) return;

    if (!referenceInput.value) referenceInput.value = createTransactionId();
    const source = customerState.accounts.find(function (account) {
      return account.accountId === sourceId && account.status === "ACTIVE";
    });
    if (!source) {
      showMessage("The selected source account is unavailable. Refresh your accounts and try again.");
      return;
    }

    customerState.pendingTransfer = {
      transactionId: referenceInput.value,
      sourceAccountId: sourceId,
      destinationAccountId: destinationId,
      amount: amountText,
      description: description
    };
    reviewLines.replaceChildren();
    addReviewLine("From your account", sourceId);
    addReviewLine("Available balance", formatCurrency(source.balance));
    addReviewLine("Destination account", destinationId);
    addReviewLine("Transfer amount", currencyFromCents(cents));
    addReviewLine("Transaction reference", referenceInput.value);
    review.hidden = false;
    review.classList.add("show");
    review.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }

  transferForm.addEventListener("submit", showTransferReview);
  document.getElementById("transfer-cancel").addEventListener("click", function () {
    review.hidden = true;
    review.classList.remove("show");
    customerState.pendingTransfer = null;
    transferForm.reset();
    referenceInput.value = createTransactionId();
    updateSelectedBalance();
  });

  document.getElementById("transfer-confirm").addEventListener("click", async function (event) {
    const button = event.currentTarget;
    if (!customerState.pendingTransfer || button.disabled) return;
    const submittedTransfer = customerState.pendingTransfer;
    button.disabled = true;
    document.getElementById("transfer-review-button").disabled = true;
    review.hidden = true;
    review.classList.remove("show");
    clearMessage();
    try {
      const response = await window.BankingApi.customerTransfer(submittedTransfer);
      if (!response || response.status !== "SUCCESS") {
        showMessage("The transaction was not confirmed as successful. Check reference "
          + submittedTransfer.transactionId + " in your transaction history.");
        customerState.pendingTransfer = null;
        transferForm.reset();
        referenceInput.value = createTransactionId();
        updateSelectedBalance();
        return;
      }
      resultLines.replaceChildren();
      appendDefinition(resultLines, "Transaction reference", response.transactionId);
      appendDefinition(resultLines, "Status", response.status);
      appendDefinition(resultLines, "Amount", formatCurrency(response.amount));
      appendDefinition(resultLines, "Processed at", formatDate(response.createdAt));
      document.getElementById("transfer-result-title").textContent = "Transfer confirmed";
      result.hidden = false;
      showMessage("Transfer completed successfully.", "success");
      customerState.pendingTransfer = null;
      transferForm.reset();
      referenceInput.value = createTransactionId();
      updateSelectedBalance();
      try {
        await Promise.all([loadProfileAndAccounts(), loadHistory(0)]);
      } catch {
        showMessage("Transfer completed, but refreshed account information could not be loaded. "
          + "Use Refresh in transaction history before making another transfer.", "warning");
      }
    } catch (error) {
      const isUncertain =
        window.BankingCommon.isAmbiguousTransactionFailure(error);
      if (isUncertain) {
        showMessage(
          "The transfer outcome may be unknown. Do not submit a new reference. Check reference "
            + submittedTransfer.transactionId
            + " in transaction history before taking further action.");
      } else {
        showMessage(error.message || "The transfer could not be completed.");
        customerState.pendingTransfer = null;
        transferForm.reset();
        referenceInput.value = createTransactionId();
        updateSelectedBalance();
      }
    } finally {
      button.disabled = false;
      document.getElementById("transfer-review-button").disabled = sourceAccount.disabled;
    }
  });

  document.getElementById("logout").addEventListener("click", async function (event) {
    const button = event.currentTarget;
    button.disabled = true;
    try {
      await window.BankingApi.logout();
      window.location.replace("/login.html");
    } catch (error) {
      showMessage(error.message || "Logout could not be completed. Please try again.");
      button.disabled = false;
    }
  });

  window.addEventListener("pagehide", function (event) {
    pageIsActive = false;
    if (!event.persisted) return;
    document.querySelector(".main").replaceChildren();
  });
  window.addEventListener("pageshow", function (event) {
    pageIsActive = true;
    if (event.persisted) window.location.reload();
  });
  document.addEventListener("visibilitychange", function () {
    pageIsActive = !document.hidden;
  });

  referenceInput.value = createTransactionId();
  loadPortal();
})();
