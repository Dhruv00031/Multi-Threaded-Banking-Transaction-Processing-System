(function () {
  "use strict";

  const form = document.getElementById("login-form");
  const username = document.getElementById("username");
  const password = document.getElementById("password");
  const submit = document.getElementById("login-submit");
  const toggle = document.getElementById("toggle-password");
  const alert = document.getElementById("login-alert");
  const customerTab = document.getElementById("customer-tab");
  const adminTab = document.getElementById("admin-tab");
  let csrf = null;
  let loginRole = "customer";

  function showAlert(message) {
    alert.textContent = message;
    alert.classList.add("show");
  }

  function clearAlert() {
    alert.textContent = "";
    alert.classList.remove("show");
  }

  async function loadCsrf() {
    const response = await fetch("/api/auth/csrf", {
      method: "GET",
      credentials: "same-origin",
      headers: { "Accept": "application/json" },
      cache: "no-store"
    });
    if (!response.ok) throw new Error("Unable to initialize secure login.");
    csrf = await response.json();
  }

  function selectRole(role) {
    loginRole = role;
    const customerSelected = role === "customer";
    customerTab.classList.toggle("active", customerSelected);
    customerTab.setAttribute("aria-pressed", String(customerSelected));
    adminTab.classList.toggle("active", !customerSelected);
    adminTab.setAttribute("aria-pressed", String(!customerSelected));
    document.getElementById("login-title").textContent =
      customerSelected ? "Customer Login" : "Admin Login";
    clearAlert();
  }

  customerTab.addEventListener("click", function () { selectRole("customer"); });
  adminTab.addEventListener("click", function () { selectRole("admin"); });

  toggle.addEventListener("click", function () {
    const shown = password.type === "text";
    password.type = shown ? "password" : "text";
    toggle.textContent = shown ? "Show" : "Hide";
    toggle.setAttribute("aria-label", shown ? "Show password" : "Hide password");
    toggle.setAttribute("aria-pressed", String(!shown));
  });

  form.addEventListener("submit", async function (event) {
    event.preventDefault();
    clearAlert();
    const userValue = username.value.trim();
    if (!userValue || !password.value) {
      showAlert("Enter both your username and password.");
      return;
    }
    submit.disabled = true;
    submit.textContent = "Signing in...";
    try {
      if (!csrf) await loadCsrf();
      const body = new URLSearchParams({ username: userValue, password: password.value });
      const endpoint = loginRole === "customer"
        ? "/api/customer/auth/login"
        : "/api/auth/login";
      const response = await fetch(endpoint, {
        method: "POST",
        credentials: "same-origin",
        headers: {
          "Accept": "application/json",
          "Content-Type": "application/x-www-form-urlencoded",
          [csrf.headerName]: csrf.token
        },
        body: body.toString(),
        cache: "no-store"
      });
      if (!response.ok) {
        showAlert("Invalid username or password.");
        return;
      }
      const identity = await response.json();
      const renewedToken = response.headers.get(csrf.headerName);
      if (renewedToken) csrf.token = renewedToken;
      if (identity.role === "ROLE_CUSTOMER") {
        window.location.replace("/customer.html");
      } else if (identity.role === "ROLE_ADMIN") {
        window.location.replace("/");
      } else {
        showAlert("Unable to verify the authenticated account.");
      }
    } catch (error) {
      showAlert("Unable to reach the login service.");
    } finally {
      submit.disabled = false;
      submit.textContent = "Sign in securely";
    }
  });

  fetch("/api/auth/me", {
    credentials: "same-origin",
    headers: { "Accept": "application/json" },
    cache: "no-store"
  }).then(function (response) {
    return response.ok ? response.json() : null;
  }).then(function (identity) {
    if (identity && identity.role === "ROLE_CUSTOMER") window.location.replace("/customer.html");
    if (identity && identity.role === "ROLE_ADMIN") window.location.replace("/");
  }).catch(function () {});

  loadCsrf().catch(function () {
    showAlert("Unable to initialize secure login.");
  });
})();
