(function () {
  "use strict";

  const form = document.getElementById("login-form");
  const username = document.getElementById("username");
  const password = document.getElementById("password");
  const submit = document.getElementById("login-submit");
  const toggle = document.getElementById("toggle-password");
  const alert = document.getElementById("login-alert");
  let csrf = null;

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
      const body = new URLSearchParams({
        username: userValue,
        password: password.value
      });
      const response = await fetch("/api/auth/login", {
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
      const renewedHeader = response.headers.get(csrf.headerName);
      if (renewedHeader) csrf.token = renewedHeader;
      window.location.replace("/");
    } catch (error) {
      showAlert("Unable to reach the login service.");
    } finally {
      submit.disabled = false;
      submit.textContent = "Sign in";
    }
  });

  loadCsrf().catch(function () {
    showAlert("Unable to initialize secure login.");
  });
})();
