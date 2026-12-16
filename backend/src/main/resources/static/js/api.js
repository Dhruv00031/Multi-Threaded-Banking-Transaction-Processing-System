(function () {
  "use strict";
  let csrfToken = null;

  async function getCsrfToken(forceRefresh) {
    if (csrfToken && !forceRefresh) return csrfToken;
    const response = await fetch("/api/auth/csrf", {
      method: "GET",
      credentials: "same-origin",
      headers: { "Accept": "application/json" },
      cache: "no-store"
    });
    if (!response.ok) throw new ApiError("Unable to initialize secure request protection.", response.status, null);
    csrfToken = await response.json();
    return csrfToken;
  }

  async function request(path, options, preserveBalanceDecimals) {
    const settings = Object.assign({
      method: "GET",
      headers: { "Accept": "application/json" },
      credentials: "same-origin",
      cache: "no-store"
    }, options || {});

    if (settings.body && !settings.headers["Content-Type"]) {
      settings.headers["Content-Type"] = "application/json";
    }
    const method = String(settings.method || "GET").toUpperCase();
    if (method !== "GET" && method !== "HEAD") {
      const csrf = await getCsrfToken();
      settings.headers[csrf.headerName] = csrf.token;
    }

    let response;
    try {
      response = await fetch(path, settings);
    } catch (error) {
      throw new ApiError("Unable to reach the Spring Boot backend. Check that it is running on port 8080.", 0, null);
    }

    let data = null;
    const text = await response.text();
    if (text) {
      try {
        const json = preserveBalanceDecimals
          ? text.replace(/("(?:balance|amount|totalSuccessfulTransactionAmount)"\s*:\s*)(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)/g, "$1\"$2\"")
          : text;
        data = JSON.parse(json);
      }
      catch (error) { data = null; }
    }

    if (!response.ok) {
      if (response.status === 401 && window.location.pathname !== "/login.html") {
        window.location.replace("/login.html");
      }
      const message = data && data.message ? data.message : "The request could not be completed.";
      throw new ApiError(message, response.status, data);
    }
    return data;
  }

  function ApiError(message, status, data) {
    this.name = "ApiError";
    this.message = message;
    this.status = status;
    this.data = data;
  }
  ApiError.prototype = Object.create(Error.prototype);

  function encodeId(value) {
    return encodeURIComponent(String(value).trim());
  }

  function queryString(parameters) {
    return Object.keys(parameters)
      .filter(function (key) {
        return parameters[key] !== null && parameters[key] !== undefined && parameters[key] !== "";
      })
      .map(function (key) {
        return encodeURIComponent(key) + "=" + encodeURIComponent(parameters[key]);
      })
      .join("&");
  }

  window.BankingApi = {
    ApiError,
    getCsrfToken,
    getAuthenticatedUser: function () {
      return request("/api/auth/me");
    },
    logout: function () {
      return request("/api/auth/logout", { method: "POST" });
    },
    getAccount: function (accountId) {
      return request("/api/accounts/" + encodeId(accountId));
    },
    getCustomer: function (customerId) {
      return request("/api/customers/" + encodeId(customerId));
    },
    deposit: function (body) {
      return request("/api/transactions/deposit", { method: "POST", body: JSON.stringify(body) });
    },
    withdraw: function (body) {
      return request("/api/transactions/withdraw", { method: "POST", body: JSON.stringify(body) });
    },
    transfer: function (body) {
      return request("/api/transactions/transfer", { method: "POST", body: JSON.stringify(body) });
    },
    getTransaction: function (transactionId) {
      return request("/api/transactions/" + encodeId(transactionId));
    },
    getExecutorStats: function () {
      return request("/api/transactions/executor/stats");
    },
    getTopAccountsReport: function () {
      return request("/api/reports/top-accounts", null, true);
    },
    getFailureReasonsReport: function () {
      return request("/api/reports/failure-reasons");
    },
    getDailyTransactionsReport: function (filters) {
      const query = queryString(filters || {});
      return request("/api/reports/daily-transactions" + (query ? "?" + query : ""), null, true);
    },
    getHighVolumeAccountsReport: function (minTransactions, page, size) {
      return request("/api/reports/high-volume-accounts?" + queryString({
        minTransactions: minTransactions,
        page: page,
        size: size
      }), null, true);
    },
    getCustomerHistoryReport: function (customerId, filters) {
      const query = queryString(filters || {});
      return request("/api/reports/customers/" + encodeId(customerId) + "/transactions"
        + (query ? "?" + query : ""), null, true);
    },
    getAdminAudit: function (filters) {
      const query = queryString(filters || {});
      return request("/api/admin/audit" + (query ? "?" + query : ""));
    },
    getAdminAttempts: function (filters) {
      const query = queryString(filters || {});
      return request("/api/admin/attempts" + (query ? "?" + query : ""));
    },
    getBenchmarkDashboard: function () {
      return request("/api/admin/performance/benchmarks");
    },
    getCustomerProfile: function () {
      return request("/api/customer/profile");
    },
    getCustomerAccounts: function () {
      return request("/api/customer/accounts", null, true);
    },
    getCustomerTransactions: function (page, size) {
      return request("/api/customer/transactions?page=" + encodeURIComponent(page || 0)
        + "&size=" + encodeURIComponent(size || 20), null, true);
    },
    customerTransfer: function (body) {
      return request("/api/customer/transfers", { method: "POST", body: JSON.stringify(body) }, true);
    }
  };
})();
