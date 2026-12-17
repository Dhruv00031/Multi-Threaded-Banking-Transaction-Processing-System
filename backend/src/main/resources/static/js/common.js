(function () {
  "use strict";

  function formatCurrency(value) {
    if (value === null || value === undefined || value === "") return "Not available";
    const number = Number(value);
    if (!Number.isFinite(number)) return "Not available";
    return new Intl.NumberFormat("en-IN", {
      style: "currency",
      currency: "INR",
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    }).format(number);
  }

  function formatDate(value) {
    if (!value) return "Not available";
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return String(value);
    return new Intl.DateTimeFormat("en-IN", {
      dateStyle: "medium",
      timeStyle: "medium"
    }).format(date);
  }

  function escapeText(value) {
    return String(value === null || value === undefined ? "" : value);
  }

  function setText(root, id, value) {
    const element = root.getElementById(id);
    if (element) element.textContent = escapeText(value);
  }

  function showAlert(element, message, type) {
    if (!element) return;
    element.textContent = message;
    element.className = "alert show " + (type || "");
  }

  function clearAlert(element) {
    if (!element) return;
    element.textContent = "";
    element.className = "alert";
  }

  function setLoading(element, loading, text) {
    if (!element) return;
    element.textContent = text || "Loading...";
    element.className = loading ? "loading show" : "loading";
  }

  function setConnectivity(online) {
    document.querySelectorAll(".status-dot").forEach(function (dot) {
      dot.className = "status-dot " + (online ? "online" : "offline");
    });
    document.querySelectorAll(".connectivity-label").forEach(function (label) {
      label.textContent = online ? "Backend online" : "Backend unavailable";
    });
  }

  function checkConnectivity() {
    return window.BankingApi.getExecutorStats()
      .then(function () { setConnectivity(true); return true; })
      .catch(function () { setConnectivity(false); return false; });
  }

  function statusBadge(status) {
    const normalized = String(status || "UNKNOWN").toLowerCase();
    const span = document.createElement("span");
    span.className = "status-badge " + normalized;
    span.textContent = String(status || "UNKNOWN");
    return span;
  }

  function uniqueTransactionId() {
    if (window.crypto && typeof window.crypto.randomUUID === "function") {
      return "TXN-" + window.crypto.randomUUID();
    }
    return "TXN-" + Date.now() + "-" + Math.random().toString(36).slice(2, 10);
  }

  function isAmbiguousTransactionFailure(error) {
    if (!error) return false;
    if (error.status === 0) return true;
    return error.status === 503
      && /outcome may be unknown/i.test(error.message || "");
  }

  function initLayout() {
    if (!document.body.classList.contains("customer-portal")) preventSensitivePageCaching();
    ensureAdminAnalyticsNavigation();
    const page = document.body.dataset.page;
    document.querySelectorAll(".nav-link").forEach(function (link) {
      if (link.dataset.page === page) link.classList.add("active");
      else link.classList.remove("active");
    });
    const toggle = document.querySelector(".nav-toggle");
    const shell = document.querySelector(".nav-shell");
    if (toggle && shell) {
      if (!shell.id) shell.id = "primary-navigation";
      toggle.setAttribute("aria-controls", shell.id);
      toggle.addEventListener("click", function () {
        shell.classList.toggle("open");
        toggle.setAttribute("aria-expanded", String(shell.classList.contains("open")));
        toggle.textContent = shell.classList.contains("open") ? "Close menu" : "Menu";
      });
    }
    initializeAuthenticatedUser();
  }

  function ensureAdminAnalyticsNavigation() {
    if (document.body.classList.contains("customer-portal")) return;
    const navigation = document.querySelector(".nav-inner");
    if (!navigation) return;

    [
      ["reports", "Reports", "/reports.html"],
      ["performance", "Performance Analytics", "/performance.html"],
      ["audit", "Audit and Attempts", "/audit.html"]
    ].forEach(function (item) {
      if (navigation.querySelector('[data-page="' + item[0] + '"]')) return;
      const link = document.createElement("a");
      link.className = "nav-link";
      link.dataset.page = item[0];
      link.href = item[2];
      link.textContent = item[1];
      const monitorLink = navigation.querySelector('[data-page="monitor"]');
      navigation.insertBefore(link, monitorLink || null);
    });
  }

  function preventSensitivePageCaching() {
    let policy = document.querySelector('meta[http-equiv="Cache-Control"]');
    if (!policy) {
      policy = document.createElement("meta");
      policy.httpEquiv = "Cache-Control";
      policy.content = "no-store";
      document.head.appendChild(policy);
    }
    window.addEventListener("pagehide", function (event) {
      if (!event.persisted) return;
      const main = document.querySelector(".main");
      if (main) {
        const notice = document.createElement("p");
        notice.className = "small-text";
        notice.textContent = "Secure page content cleared.";
        main.replaceChildren(notice);
      }
    });
    window.addEventListener("pageshow", function (event) {
      if (event.persisted) window.location.reload();
    });
  }

  async function initializeAuthenticatedUser() {
    if (window.location.pathname === "/login.html"
        || document.body.classList.contains("customer-portal")) return;
    try {
      const user = await window.BankingApi.getAuthenticatedUser();
      const topbar = document.querySelector(".topbar-inner");
      if (topbar) {
        let sessionBox = topbar.querySelector(".authenticated-user");
        if (!sessionBox) {
          sessionBox = document.createElement("div");
          sessionBox.className = "authenticated-user";
          topbar.appendChild(sessionBox);
        }
        sessionBox.replaceChildren();
        const identity = document.createElement("span");
        identity.textContent = user.fullName;
        const role = document.createElement("span");
        role.className = "role-indicator";
        role.textContent = user.role === "ROLE_ADMIN" ? "Administrator" : "Customer";
        sessionBox.append(identity, role);
        const logoutButton = document.createElement("button");
        logoutButton.type = "button";
        logoutButton.className = "button secondary";
        logoutButton.textContent = "Logout";
        logoutButton.addEventListener("click", async function () {
          logoutButton.disabled = true;
          try {
            await window.BankingApi.logout();
            window.location.replace("/login.html");
          } catch (error) {
            if (error.status === 401 || error.status === 403) {
              window.location.replace("/login.html");
            } else {
              alert("Logout could not be completed. Please try again.");
            }
          } finally {
            logoutButton.disabled = false;
          }
        });
        sessionBox.appendChild(logoutButton);
      }
    } catch (error) {
      if (error.status === 401) window.location.replace("/login.html");
    }
  }

  window.BankingCommon = {
    formatCurrency,
    formatDate,
    escapeText,
    setText,
    showAlert,
    clearAlert,
    setLoading,
    setConnectivity,
    checkConnectivity,
    statusBadge,
    uniqueTransactionId,
    isAmbiguousTransactionFailure
  };

  initLayout();
})();
