(function () {
  "use strict";

  async function request(path, options) {
    const settings = Object.assign({
      method: "GET",
      headers: { "Accept": "application/json" }
    }, options || {});

    if (settings.body && !settings.headers["Content-Type"]) {
      settings.headers["Content-Type"] = "application/json";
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
      try { data = JSON.parse(text); }
      catch (error) { data = null; }
    }

    if (!response.ok) {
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

  window.BankingApi = {
    ApiError,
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
    }
  };
})();
