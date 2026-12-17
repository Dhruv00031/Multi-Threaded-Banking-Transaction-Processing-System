const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const test = require("node:test");
const vm = require("node:vm");

const repositoryRoot = path.resolve(__dirname, "../../..");
const commonScript = fs.readFileSync(
  path.join(repositoryRoot, "src/main/resources/static/js/common.js"),
  "utf8");

function loadCommonScript() {
  const document = {
    body: {
      classList: {
        contains: () => true
      },
      dataset: {}
    },
    querySelectorAll: () => [],
    querySelector: () => null
  };
  const window = {
    location: { pathname: "/login.html" },
    crypto: { randomUUID: () => "00000000-0000-4000-8000-000000000000" },
    addEventListener: () => {}
  };
  const context = { window, document, console, Intl };
  vm.createContext(context);
  vm.runInContext(commonScript, context);
  return context.window.BankingCommon;
}

test("network failures are classified as ambiguous transaction outcomes", () => {
  const common = loadCommonScript();
  assert.equal(common.isAmbiguousTransactionFailure({ status: 0, message: "Connection lost" }), true);
  assert.equal(common.isAmbiguousTransactionFailure({
    status: 503,
    message: "The transaction outcome may be unknown"
  }), true);
});

test("definitive rejection and unavailable executor responses are not ambiguous", () => {
  const common = loadCommonScript();
  assert.equal(common.isAmbiguousTransactionFailure({
    status: 409,
    message: "Insufficient funds"
  }), false);
  assert.equal(common.isAmbiguousTransactionFailure({
    status: 404,
    message: "Account not found"
  }), false);
  assert.equal(common.isAmbiguousTransactionFailure({
    status: 503,
    message: "Transaction executor rejected the request"
  }), false);
});

test("definitive customer outcomes reset the form and create a fresh reference", () => {
  const customerScript = fs.readFileSync(
    path.join(repositoryRoot, "src/main/resources/static/js/customer.js"),
    "utf8");
  assert.match(customerScript, /transferForm\.reset\(\)/);
  assert.match(customerScript, /referenceInput\.value = createTransactionId\(\)/);
  assert.match(customerScript, /customerState\.pendingTransfer = null/);
});

test("administrator forms reset after definitive outcomes and preserve ambiguous outcomes", () => {
  for (const fileName of ["deposit.js", "withdrawal.js", "transfer.js"]) {
    const script = fs.readFileSync(
      path.join(repositoryRoot, "src/main/resources/static/js", fileName),
      "utf8");
    assert.match(script, /form\.reset\(\)/);
    assert.match(script, /txnInput\.value = BankingCommon\.uniqueTransactionId\(\)/);
    assert.match(script, /pending = null/);
    assert.match(script, /isAmbiguousTransactionFailure\(error\)/);
  }
});
