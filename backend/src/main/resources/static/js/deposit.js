(function () {
  "use strict";
  const form = document.getElementById("deposit-form");
  const accountInput = document.getElementById("deposit-account");
  const txnInput = document.getElementById("deposit-transaction-id");
  const amountInput = document.getElementById("deposit-amount");
  const descriptionInput = document.getElementById("deposit-description");
  const submit = document.getElementById("deposit-submit");
  const confirm = document.getElementById("deposit-confirm");
  const cancel = document.getElementById("deposit-cancel");
  const loading = document.getElementById("deposit-loading");
  const alert = document.getElementById("deposit-alert");
  const review = document.getElementById("deposit-review");
  const reviewLines = document.getElementById("deposit-review-lines");
  const receipt = document.getElementById("deposit-receipt");
  const receiptLines = document.getElementById("deposit-receipt-lines");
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
      addLine(reviewLines, "Current balance", BankingCommon.formatCurrency(account.balance));
      addLine(reviewLines, "Deposit amount", BankingCommon.formatCurrency(amount));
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
      const response = await BankingApi.deposit(pending);
      receiptLines.textContent = "";
      addLine(receiptLines, "Transaction ID", response.transactionId);
      addLine(receiptLines, "Status", response.status);
      addLine(receiptLines, "Amount", BankingCommon.formatCurrency(response.amount));
      addLine(receiptLines, "Updated balance", BankingCommon.formatCurrency(response.destinationBalance));
      addLine(receiptLines, "Created at", BankingCommon.formatDate(response.createdAt));
      receipt.classList.add("show");
      BankingCommon.showAlert(alert, "Deposit submitted successfully.", "success");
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
