(function () {
  "use strict";

  function required(value) {
    return String(value || "").trim().length > 0;
  }

  function maxLength(value, max) {
    return String(value || "").length <= max;
  }

  function parseAmount(value) {
    const text = String(value || "").trim();
    if (!/^(?:0|[1-9]\d*)(?:\.\d{1,2})?$/.test(text)) return null;
    const amount = Number(text);
    if (!Number.isFinite(amount) || amount <= 0) return null;
    return text;
  }

  function setFieldError(input, message) {
    if (!input) return;
    input.setAttribute("aria-invalid", message ? "true" : "false");
    const container = input.closest(".field");
    const target = container ? container.querySelector(".field-error") : null;
    if (target) target.textContent = message || "";
  }

  window.BankingValidation = { required, maxLength, parseAmount, setFieldError };
})();
