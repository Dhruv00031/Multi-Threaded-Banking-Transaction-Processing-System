(function () {
  "use strict";
  const form = document.getElementById("withdrawal-form");
  const accountInput = document.getElementById("withdrawal-account");
  const txnInput = document.getElementById("withdrawal-transaction-id");
  const amountInput = document.getElementById("withdrawal-amount");
  const descriptionInput = document.getElementById("withdrawal-description");
  const submit = document.getElementById("withdrawal-submit");
  const confirm = document.getElementById("withdrawal-confirm");
  const cancel = document.getElementById("withdrawal-cancel");
  const loading = document.getElementById("withdrawal-loading");
  const alert = document.getElementById("withdrawal-alert");
  const review = document.getElementById("withdrawal-review");
  const reviewLines = document.getElementById("withdrawal-review-lines");
  const receipt = document.getElementById("withdrawal-receipt");
  const receiptLines = document.getElementById("withdrawal-receipt-lines");
  let pending = null;
  txnInput.value = BankingCommon.uniqueTransactionId();

  function addLine(container, label, value) {
    const line = document.createElement("div");
    line.className = "review-line";
    const span = document.createElement("span");
    const strong = document.createElement("strong");
    span.textContent = label;
    strong.textContent = value;
    line.append(span, strong);
    container.appendChild(line);
  }

  form.addEventListener("submit", async function (event) {
    event.preventDefault();
    [accountInput, amountInput, descriptionInput].forEach(function (input) { BankingValidation.setFieldError(input, ""); });
    BankingCommon.clearAlert(alert);
    receipt.classList.remove("show");
    const accountId = accountInput.value.trim();
    const amount = BankingValidation.parseAmount(amountInput.value);
    const description = descriptionInput.value.trim();
    let valid = true;
    if (!BankingValidation.required(accountId) || !BankingValidation.maxLength(accountId, 36)) {
      BankingValidation.setFieldError(accountInput, !accountId ? "Account ID is required." : "Account ID must be 36 characters or fewer.");
      valid = false;
    }
    if (!amount) {
      BankingValidation.setFieldError(amountInput, "Enter a positive amount with no more than two decimal places.");
      valid = false;
    }
    if (description.length > 255) {
      BankingValidation.setFieldError(descriptionInput, "Description must be 255 characters or fewer.");
      valid = false;
    }
    if (!valid) return;

    submit.disabled = true;
    BankingCommon.setLoading(loading, true);
    try {
      const account = await BankingApi.getAccount(accountId);
      if (String(account.status).toUpperCase() !== "ACTIVE") throw new Error("The account is not active.");
      pending = { transactionId: txnInput.value, accountId: accountId, amount: amount, description: description };
      reviewLines.textContent = "";
      addLine(reviewLines, "Account ID", account.accountId);
      addLine(reviewLines, "Available balance", BankingCommon.formatCurrency(account.balance));
      addLine(reviewLines, "Withdrawal amount", BankingCommon.formatCurrency(amount));
      addLine(reviewLines, "Transaction ID", pending.transactionId);
      review.classList.add("show");
    } catch (error) {
      BankingCommon.showAlert(alert, error.status === 404 ? "Account not found. Verify the account ID." : error.message, "error");
      pending = null;
    } finally {
      BankingCommon.setLoading(loading, false);
      submit.disabled = false;
    }
  });

  cancel.addEventListener("click", function () {
    review.classList.remove("show");
    pending = null;
    form.reset();
    txnInput.value = BankingCommon.uniqueTransactionId();
  });
  confirm.addEventListener("click", async function () {
    if (!pending) return;
    confirm.disabled = true;
    submit.disabled = true;
    review.classList.remove("show");
    BankingCommon.clearAlert(alert);
    try {
      const response = await BankingApi.withdraw(pending);
      receiptLines.textContent = "";
      addLine(receiptLines, "Transaction ID", response.transactionId);
      addLine(receiptLines, "Status", response.status);
      addLine(receiptLines, "Amount", BankingCommon.formatCurrency(response.amount));
      addLine(receiptLines, "Updated balance", BankingCommon.formatCurrency(response.sourceBalance));
      addLine(receiptLines, "Created at", BankingCommon.formatDate(response.createdAt));
      receipt.classList.add("show");
      BankingCommon.showAlert(alert, "Withdrawal submitted successfully.", "success");
      form.reset();
      txnInput.value = BankingCommon.uniqueTransactionId();
      pending = null;
    } catch (error) {
      const isUncertain = BankingCommon.isAmbiguousTransactionFailure(error);
      if (isUncertain) {
        BankingCommon.showAlert(
          alert,
          "The connection was interrupted. The transaction outcome is unknown. "
            + "Check transaction ID " + pending.transactionId
            + " before retrying.",
          "error");
      } else {
        BankingCommon.showAlert(alert, error.message, "error");
        pending = null;
        form.reset();
        txnInput.value = BankingCommon.uniqueTransactionId();
      }
    } finally {
      confirm.disabled = false;
      submit.disabled = false;
    }
  });
  BankingCommon.checkConnectivity();
})();
