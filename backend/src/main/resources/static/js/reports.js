(function () {
  "use strict";

  const pageSize = 20;
  const typeSeries = [
    { key: "DEPOSIT", label: "Deposits", color: "#176b43" },
    { key: "WITHDRAWAL", label: "Withdrawals", color: "#d18b16" },
    { key: "TRANSFER", label: "Transfers", color: "#1f63a4" }
  ];
  let volumePage = 0;
  let volumePageCount = 0;
  let volumeThreshold = "100";
  let historyPage = 0;
  let historyPageCount = 0;
  let historyCustomerId = "";
  let historyFilters = {};

  function text(value) {
    return value === null || value === undefined || value === "" ? "Not available" : String(value);
  }

  function amount(value) {
    if (value === null || value === undefined || value === "") return "Not available";
    const match = /^(-?)(\d+)(?:\.(\d{1,2}))?$/.exec(String(value));
    if (!match) return BankingCommon.formatCurrency(value);
    const cents = BigInt(match[2]) * 100n + BigInt((match[3] || "").padEnd(2, "0"));
    const rupees = new Intl.NumberFormat("en-IN").format(cents / 100n);
    const paise = (cents % 100n).toString().padStart(2, "0");
    return (match[1] ? "-" : "") + "₹" + rupees + "." + paise;
  }

  function makeTable(container, headers, rows, emptyText) {
    container.replaceChildren();
    if (!rows.length) {
      const empty = document.createElement("p");
      empty.className = "empty-state";
      empty.textContent = emptyText;
      container.appendChild(empty);
      return;
    }
    const table = document.createElement("table");
    table.className = "data-table";
    const head = document.createElement("thead");
    const headingRow = document.createElement("tr");
    headers.forEach(function (label) {
      const th = document.createElement("th");
      th.scope = "col";
      th.textContent = label;
      headingRow.appendChild(th);
    });
    head.appendChild(headingRow);
    const body = document.createElement("tbody");
    rows.forEach(function (row) {
      const tr = document.createElement("tr");
      row.forEach(function (value) {
        const td = document.createElement("td");
        td.textContent = text(value);
        tr.appendChild(td);
      });
      body.appendChild(tr);
    });
    table.append(head, body);
    container.appendChild(table);
  }

  function reportError(name, error) {
    BankingCommon.showAlert(
      document.getElementById(name + "-alert"),
      "Report data is unavailable. " + (error.message || "Please try again."),
      "error");
  }

  function startLoading(name, value) {
    BankingCommon.clearAlert(document.getElementById(name + "-alert"));
    BankingCommon.setLoading(document.getElementById(name + "-loading"), value);
  }

  async function loadTopAccounts() {
    startLoading("top", true);
    try {
      const rows = await BankingApi.getTopAccountsReport();
      makeTable(document.getElementById("top-table"),
        ["Rank", "Account ID", "Customer", "Successful activity count", "Activity amount"],
        rows.map(function (row, index) {
          return [index + 1, row.accountId, row.customerName, row.successfulTransactionCount,
            amount(row.totalSuccessfulTransactionAmount)];
        }),
        "No successful account activity was found.");
      BankingCharts.renderGroupedBars(
        document.getElementById("top-chart"),
        rows.map(function (row, index) {
          return { label: String(index + 1) + ". " + row.accountId, values: { count: row.successfulTransactionCount } };
        }),
        [{ key: "count", label: "Successful account activity", color: "#1f63a4" }],
        "Successful activity count by top account",
        function (value) { return String(value); });
    } catch (error) {
      reportError("top", error);
    } finally {
      startLoading("top", false);
    }
  }

  async function loadFailures() {
    startLoading("failure", true);
    try {
      const rows = await BankingApi.getFailureReasonsReport();
      makeTable(document.getElementById("failure-table"),
        ["Category", "Reason", "Transaction status", "Failed transaction count"],
        rows.map(function (row) {
          return [row.errorCategory, row.failureReason, row.transactionStatus, row.failedTransactionCount];
        }),
        "No matching persisted failed or rejected transactions were found.");
      BankingCharts.renderGroupedBars(
        document.getElementById("failure-chart"),
        rows.map(function (row) {
          return {
            label: text(row.errorCategory) + " / " + text(row.transactionStatus),
            values: { count: row.failedTransactionCount }
          };
        }),
        [{ key: "count", label: "Persisted failed transactions", color: "#a12b2b" }],
        "Persisted failed transaction counts by reason",
        function (value) { return String(value); });
    } catch (error) {
      reportError("failure", error);
    } finally {
      startLoading("failure", false);
    }
  }

  async function loadDaily() {
    startLoading("daily", true);
    const filters = {
      fromDate: document.getElementById("daily-from").value,
      toDate: document.getElementById("daily-to").value
    };
    try {
      const rows = await BankingApi.getDailyTransactionsReport(filters);
      makeTable(document.getElementById("daily-table"),
        ["Date", "Type", "Successful count", "Total successful amount"],
        rows.map(function (row) {
          return [row.transactionDate, row.transactionType, row.successfulTransactionCount,
            amount(row.totalSuccessfulTransactionAmount)];
        }),
        "No successful transactions were found for the selected date range.");
      const byDate = new Map();
      rows.forEach(function (row) {
        if (!byDate.has(row.transactionDate)) {
          byDate.set(row.transactionDate, { label: row.transactionDate, values: {} });
        }
        byDate.get(row.transactionDate).values[row.transactionType] =
          Number(row.totalSuccessfulTransactionAmount);
      });
      BankingCharts.renderGroupedBars(
        document.getElementById("daily-chart"),
        Array.from(byDate.values()),
        typeSeries,
        "Daily successful transaction amounts by type in Indian rupees",
        amount);
    } catch (error) {
      reportError("daily", error);
    } finally {
      startLoading("daily", false);
    }
  }

  function validThreshold(value) {
    if (!/^\d+$/.test(value)) return false;
    try {
      return BigInt(value) <= 9223372036854775807n;
    } catch (error) {
      return false;
    }
  }

  async function loadVolume() {
    startLoading("volume", true);
    try {
      const result = await BankingApi.getHighVolumeAccountsReport(
        volumeThreshold, volumePage, pageSize);
      volumePageCount = result.totalPages;
      makeTable(document.getElementById("volume-table"),
        ["Account ID", "Customer ID", "Customer", "Successful activity count", "Activity amount"],
        result.content.map(function (row) {
          return [row.accountId, row.customerId, row.customerName, row.successfulTransactionCount,
            amount(row.totalSuccessfulTransactionAmount)];
        }),
        "No accounts exceed this transaction threshold.");
      updatePagination("volume", volumePage, volumePageCount, result.totalElements, "accounts");
    } catch (error) {
      reportError("volume", error);
    } finally {
      startLoading("volume", false);
    }
  }

  function historyRequestFilters() {
    return {
      transactionType: document.getElementById("history-type").value,
      status: document.getElementById("history-status").value,
      fromDate: document.getElementById("history-from").value,
      toDate: document.getElementById("history-to").value,
      page: historyPage,
      size: pageSize
    };
  }

  async function loadHistory() {
    startLoading("history", true);
    try {
      const result = await BankingApi.getCustomerHistoryReport(
        historyCustomerId, Object.assign({}, historyFilters, { page: historyPage, size: pageSize }));
      historyPageCount = result.totalPages;
      makeTable(document.getElementById("history-table"),
        ["Transaction reference", "Type", "Amount", "Status", "Timestamp", "Source account", "Destination account"],
        result.content.map(function (row) {
          return [row.transactionId, row.transactionType, amount(row.amount), row.status,
            BankingCommon.formatDate(row.createdAt), row.sourceAccountId, row.destinationAccountId];
        }),
        "No transactions match this customer and filter selection.");
      updatePagination("history", historyPage, historyPageCount, result.totalElements, "transactions");
    } catch (error) {
      reportError("history", error);
    } finally {
      startLoading("history", false);
    }
  }

  function updatePagination(name, page, totalPages, totalElements, itemName) {
    const info = totalPages === 0
      ? "No pages · 0 " + itemName
      : "Page " + (page + 1) + " of " + totalPages + " · " + totalElements + " " + itemName;
    document.getElementById(name + "-page-info").textContent = info;
    document.getElementById(name + "-previous").disabled = page <= 0;
    document.getElementById(name + "-next").disabled = totalPages === 0 || page + 1 >= totalPages;
  }

  document.getElementById("top-refresh").addEventListener("click", loadTopAccounts);
  document.getElementById("failure-refresh").addEventListener("click", loadFailures);
  document.getElementById("daily-form").addEventListener("submit", function (event) {
    event.preventDefault();
    const from = document.getElementById("daily-from").value;
    const to = document.getElementById("daily-to").value;
    if (from && to && from > to) {
      reportError("daily", { message: "The start date must not be after the end date." });
      return;
    }
    loadDaily();
  });
  document.getElementById("daily-refresh").addEventListener("click", loadDaily);
  document.getElementById("volume-form").addEventListener("submit", function (event) {
    event.preventDefault();
    const input = document.getElementById("volume-threshold");
    if (!input.value || !validThreshold(input.value)) {
      reportError("volume", { message: "Enter a whole-number threshold within the supported range." });
      input.focus();
      return;
    }
    volumeThreshold = BigInt(input.value).toString();
    volumePage = 0;
    loadVolume();
  });
  document.getElementById("volume-refresh").addEventListener("click", loadVolume);
  document.getElementById("volume-previous").addEventListener("click", function () {
    if (volumePage > 0) { volumePage -= 1; loadVolume(); }
  });
  document.getElementById("volume-next").addEventListener("click", function () {
    if (volumePage + 1 < volumePageCount) { volumePage += 1; loadVolume(); }
  });
  document.getElementById("history-form").addEventListener("submit", function (event) {
    event.preventDefault();
    const customer = document.getElementById("history-customer").value.trim();
    const from = document.getElementById("history-from").value;
    const to = document.getElementById("history-to").value;
    if (!customer || customer.length > 36) {
      reportError("history", { message: "Enter a customer ID containing 1 to 36 characters." });
      return;
    }
    if (from && to && from > to) {
      reportError("history", { message: "The start date must not be after the end date." });
      return;
    }
    historyCustomerId = customer;
    historyPage = 0;
    historyFilters = historyRequestFilters();
    loadHistory();
  });
  document.getElementById("history-refresh").addEventListener("click", function () {
    if (historyCustomerId) loadHistory();
  });
  document.getElementById("history-previous").addEventListener("click", function () {
    if (historyPage > 0) { historyPage -= 1; loadHistory(); }
  });
  document.getElementById("history-next").addEventListener("click", function () {
    if (historyPage + 1 < historyPageCount) { historyPage += 1; loadHistory(); }
  });

  BankingCommon.checkConnectivity();
  loadTopAccounts();
  loadFailures();
  loadDaily();
  loadVolume();
})();
