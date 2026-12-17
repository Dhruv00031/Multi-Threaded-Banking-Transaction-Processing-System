(function () {
  "use strict";
  const form = document.getElementById("transfer-form");
  const sourceInput = document.getElementById("transfer-source");
  const destinationInput = document.getElementById("transfer-destination");
  const txnInput = document.getElementById("transfer-transaction-id");
  const amountInput = document.getElementById("transfer-amount");
  const descriptionInput = document.getElementById("transfer-description");
  const submit = document.getElementById("transfer-submit");
  const confirm = document.getElementById("transfer-confirm");
  const cancel = document.getElementById("transfer-cancel");
  const loading = document.getElementById("transfer-loading");
  const alert = document.getElementById("transfer-alert");
  const review = document.getElementById("transfer-review");
  const reviewLines = document.getElementById("transfer-review-lines");
  const receipt = document.getElementById("transfer-receipt");
  const receiptLines = document.getElementById("transfer-receipt-lines");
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
    [sourceInput, destinationInput, amountInput, descriptionInput].forEach(function (input) { BankingValidation.setFieldError(input, ""); });
    BankingCommon.clearAlert(alert);
    receipt.classList.remove("show");
    const sourceId = sourceInput.value.trim();
    const destinationId = destinationInput.value.trim();
    const amount = BankingValidation.parseAmount(amountInput.value);
    const description = descriptionInput.value.trim();
    let valid = true;
    if (!BankingValidation.required(sourceId) || !BankingValidation.maxLength(sourceId, 36)) {
      BankingValidation.setFieldError(sourceInput, !sourceId ? "Source account ID is required." : "Source account ID must be 36 characters or fewer.");
      valid = false;
    }
    if (!BankingValidation.required(destinationId) || !BankingValidation.maxLength(destinationId, 36)) {
      BankingValidation.setFieldError(destinationInput, !destinationId ? "Destination account ID is required." : "Destination account ID must be 36 characters or fewer.");
      valid = false;
    }
    if (sourceId && destinationId && sourceId === destinationId) {
      BankingValidation.setFieldError(destinationInput, "Source and destination accounts must be different.");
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
      const source = await BankingApi.getAccount(sourceId);
      const destination = await BankingApi.getAccount(destinationId);
      if (String(source.status).toUpperCase() !== "ACTIVE") throw new Error("The source account is not active.");
      if (String(destination.status).toUpperCase() !== "ACTIVE") throw new Error("The destination account is not active.");
      pending = { transactionId: txnInput.value, sourceAccountId: sourceId, destinationAccountId: destinationId, amount: amount, description: description };
      reviewLines.textContent = "";
      addLine(reviewLines, "Source account", source.accountId);
      addLine(reviewLines, "Source available balance", BankingCommon.formatCurrency(source.balance));
      addLine(reviewLines, "Destination account", destination.accountId);
      addLine(reviewLines, "Transfer amount", BankingCommon.formatCurrency(amount));
      addLine(reviewLines, "Transaction ID", pending.transactionId);
      review.classList.add("show");
    } catch (error) {
      let message = error.message;
      if (error.status === 404) message = "One or both accounts were not found. Verify both account IDs.";
      BankingCommon.showAlert(alert, message, "error");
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
      const response = await BankingApi.transfer(pending);
      receiptLines.textContent = "";
      addLine(receiptLines, "Transaction ID", response.transactionId);
      addLine(receiptLines, "Status", response.status);
      addLine(receiptLines, "Amount", BankingCommon.formatCurrency(response.amount));
      addLine(receiptLines, "Source updated balance", BankingCommon.formatCurrency(response.sourceBalance));
      addLine(receiptLines, "Destination updated balance", BankingCommon.formatCurrency(response.destinationBalance));
      addLine(receiptLines, "Created at", BankingCommon.formatDate(response.createdAt));
      receipt.classList.add("show");
      BankingCommon.showAlert(alert, "Fund transfer submitted successfully.", "success");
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
