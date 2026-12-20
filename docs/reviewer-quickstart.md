# Quick start for evaluators

This guide takes a reviewer from a clean clone to a running demonstration and
reproducible tests. The application is an academic banking simulation, not a
production banking service. No existing administrator or customer password is
needed.

## 1. Clone and prerequisites

Install Java 17 JDK, Maven (3.9 or compatible), MySQL 8 (8.4 recommended) and
a MySQL command-line client. PowerShell 7 is used for the Windows examples;
Node.js is optional and needed only for the JavaScript tests.

```sh
git clone https://github.com/Dhruv00031/Multi-Threaded-Banking-Transaction-Processing-System.git
cd Multi-Threaded-Banking-Transaction-Processing-System
java -version
mvn -version
mysql --version
```

Run all commands from the repository root unless indicated otherwise.
Use executables on PATH or their actual location on your machine.

## 2. Initialize two fresh, disposable databases

Start MySQL and open its client:

```sh
mysql -u root -p
```

Use a local development server and an account authorized to create these
databases. If either name already exists, stop and use a clean local instance
or consult [the setup guide](setup-guide.md) for an existing installation.
Do not drop or overwrite existing records.

In the MySQL client, execute each statement and stop if any reports an error:

```sql
CREATE DATABASE banking_db;
USE banking_db;
SOURCE database/schema.sql;
SOURCE database/indexes.sql;
SOURCE database/sample-data.sql;

CREATE DATABASE banking_test_db;
USE banking_test_db;
SOURCE database/schema.sql;
SOURCE database/indexes.sql;
SHOW TABLES;
EXIT;
```

The current fresh schema defines eight tables, including credential and
attempt tables. The sample data belongs in the demonstration database only.
The schema and indexes must be installed in both databases. The seed and
index scripts are intended for fresh databases; do not repeat them blindly.
Existing databases must follow the migration instructions in the setup guide.

Never use a database containing real banking or irreplaceable data.

## 3. Set database credentials

Use your own credentials. Do not store them in source files or share them.

PowerShell:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_db'
$env:DB_USERNAME = 'root'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:ADMIN_BOOTSTRAP_ENABLED = 'false'
$env:CUSTOMER_BOOTSTRAP_ENABLED = 'false'
```

On Bash, the equivalent is:

```bash
export DB_URL='jdbc:mysql://localhost:3306/banking_db'
export DB_USERNAME='root'
read -rsp 'MySQL password: ' DB_PASSWORD; echo
export DB_PASSWORD
export ADMIN_BOOTSTRAP_ENABLED=false CUSTOMER_BOOTSTRAP_ENABLED=false
```

Adjust the server, port and database user for your own installation. Keep the
database name literal as shown for each activity.

## 4. Provision reviewer logins and start the website

Customer records and login credentials are distinct. The seed creates
CUST-1001, CUST-1002 and CUST-1003 with accounts ACC-1001, ACC-1002 and
ACC-1003, respectively; it creates no login passwords.

The existing opt-in bootstrap services create credential mappings and hash
passwords with BCrypt. Choose distinct admin and customer usernames and
passwords of at least 12 characters and at most 72 UTF-8 bytes.

In the same PowerShell terminal:

```powershell
$env:ADMIN_BOOTSTRAP_ENABLED = 'true'
$env:ADMIN_USERNAME = 'reviewer-admin'
$env:ADMIN_FULL_NAME = 'Project Reviewer'
$env:ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Choose administrator password' -AsSecureString)).Password

$env:CUSTOMER_BOOTSTRAP_ENABLED = 'true'
$env:CUSTOMER_BOOTSTRAP_CUSTOMER_ID = 'CUST-1001'
$env:CUSTOMER_BOOTSTRAP_USERNAME = 'reviewer-customer'
$env:CUSTOMER_BOOTSTRAP_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Choose customer password' -AsSecureString)).Password

mvn -f backend/pom.xml spring-boot:run
```

For Bash, use the same settings with `export` and read passwords without echo:

```bash
export ADMIN_BOOTSTRAP_ENABLED=true ADMIN_USERNAME=reviewer-admin
export ADMIN_FULL_NAME='Project Reviewer'
export CUSTOMER_BOOTSTRAP_ENABLED=true CUSTOMER_BOOTSTRAP_CUSTOMER_ID=CUST-1001
export CUSTOMER_BOOTSTRAP_USERNAME=reviewer-customer
read -rsp 'Choose administrator password: ' ADMIN_PASSWORD; echo
read -rsp 'Choose customer password: ' CUSTOMER_BOOTSTRAP_PASSWORD; echo
export ADMIN_PASSWORD CUSTOMER_BOOTSTRAP_PASSWORD
mvn -f backend/pom.xml spring-boot:run
```

Wait for successful startup and provisioning messages. Open
http://localhost:8080/login.html and check the two logins (log out between
roles). Existing credential mappings are preserved, not reset: if provisioning
reports an existing mapping, the previously chosen password still applies.

Stop the application with Ctrl+C. Disable bootstrap and remove the temporary
login passwords from the terminal environment, then restart:

```powershell
$env:ADMIN_BOOTSTRAP_ENABLED = 'false'
$env:CUSTOMER_BOOTSTRAP_ENABLED = 'false'
Remove-Item Env:ADMIN_PASSWORD, Env:CUSTOMER_BOOTSTRAP_PASSWORD -ErrorAction SilentlyContinue
mvn -f backend/pom.xml spring-boot:run
```

Bash equivalent:

```bash
export ADMIN_BOOTSTRAP_ENABLED=false CUSTOMER_BOOTSTRAP_ENABLED=false
unset ADMIN_PASSWORD CUSTOMER_BOOTSTRAP_PASSWORD
mvn -f backend/pom.xml spring-boot:run
```

For a second customer, stop the app and repeat only customer provisioning
with CUST-1002 and a distinct username/password, then disable it again.
No personal credentials from the repository owner are needed.

## 5. Demonstrate the system

- Customer: log in, inspect the owned account and history, transfer to a
  valid destination, and confirm that another customer's account cannot be
  used as the source.
- Admin: inspect accounts, deposit, withdraw, transfer, query transactions,
  display reports, audit and attempts, and inspect the system monitor.
- Check success and rejection outcomes using the actual records.
- Live executor counters show the current process; idle workers and an empty
  queue between operations are normal. Historical benchmark charts are separate.
- Log out between roles and verify protected routes require authentication.

The [demo guide](demo-guide.md) and [browser checklist](browser-acceptance.md)
provide the fuller demonstration.

## 6. Run automated tests

Stop the demonstration server. Ensure both bootstrap flags are false.
From the repository root:

```sh
mvn -f backend/pom.xml clean test
node --test backend/src/test/js/transaction-lifecycle.test.js
```

Node is optional. The regular Maven suite does not run the opt-in MySQL
integration or large benchmark classes.

For real MySQL integration tests, switch to the dedicated test database;
use the corresponding authorized database user/password if different.

PowerShell:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_INTEGRATION_TESTS = 'true'
try {
    mvn -f backend/pom.xml '-Dtest=MySqlCustomerOwnershipIT,MySqlTransactionRollbackIT,MySqlConcurrentTransactionIT,MySqlExecutorSaturationIT,MySqlReportsIT' test
    if ($LASTEXITCODE -ne 0) { throw 'Integration suite failed' }
} finally {
    Remove-Item Env:DB_INTEGRATION_TESTS -ErrorAction SilentlyContinue
}
```

Bash:

```bash
export DB_URL='jdbc:mysql://localhost:3306/banking_test_db'
DB_INTEGRATION_TESTS=true mvn -f backend/pom.xml '-Dtest=MySqlCustomerOwnershipIT,MySqlTransactionRollbackIT,MySqlConcurrentTransactionIT,MySqlExecutorSaturationIT,MySqlReportsIT' test
```

Check the Maven test counts and exit code, not merely whether the application
starts. The named suite includes the mandatory 10-round withdrawal race:
one withdrawal of 7,000 or 5,000 succeeds from a 10,000 opening balance and the
other is rejected. Final balance must be 3,000 or 5,000, never negative.
See [testing instructions](testing-guide.md) for each scenario.

## 7. Reproduce a 50,000-operation benchmark

No admin or customer credentials are needed for this service-level test.
It creates 500 simulated customers and 1,000 workload accounts plus a warm-up
account. The workload consists of 20,000 deposits, 15,000 withdrawals and
15,000 transfers. Forty client callers submit through the bounded executor;
1, 5, 10 or 20 workers process the workload. This is not 50,000 simultaneous
threads or a frontend HTTP-load test.

Use a separate disposable clone and isolated MySQL instance initialized as
above. The runner writes into docs/performance and retains benchmark rows.
Do not run it over the submitted evidence or an existing benchmark namespace.
Keep the original repository unmodified. Reconfigure DB_URL to the isolated
instance's actual port and the literal banking_test_db name.
In that disposable clone only, move the existing aggregate
`benchmark-results.json`, `benchmark-results.csv` and
`performance-analysis.md` from docs/performance into a separate evidence
directory outside the clone before the first new run. The writer reads
existing JSON results when generating the comparison. Keep the three new
output files together for later configurations; archive their snapshots
between runs. Never move or edit the original submission's evidence.

Start with a 100-operation smoke run:

```powershell
& ./backend/scripts/Invoke-LargeScaleBenchmark.ps1 -Operations 100 -WorkerCount 1 -ConfirmBenchmark -MavenExecutable (Get-Command mvn -ErrorAction Stop).Source
```

Use the guarded cleanup and evidence-copy instructions in the
[benchmark guide](performance/benchmark-guide.md) before the next run.
Verify authorization, exact run prefix, and row counts before manually
committing cleanup. Never use an indiscriminate deletion.

Then run one 50,000-operation configuration at a time, for example:

```powershell
& ./backend/scripts/Invoke-LargeScaleBenchmark.ps1 -Operations 50000 -WorkerCount 1 -ConfirmBenchmark -MavenExecutable (Get-Command mvn -ErrorAction Stop).Source
```

Repeat separately for worker counts 5, 10 and 20, preserving evidence and
using an empty benchmark namespace before each configuration. Do not run
these concurrently.

On Bash, after the same database safety and evidence checks:

```bash
DB_LARGE_SCALE_BENCHMARK=true LARGE_SCALE_BENCHMARK_OPERATIONS=50000 TRANSACTION_WORKER_COUNT=1 mvn -f backend/pom.xml '-Dtest=MySqlLargeScaleTransactionBenchmarkIT' test
```

To smoke test with Bash, change the count to 100. Use the guide's cleanup
procedure before the next configuration. Capture results, reconcile balances
and compare TPS and latency using the same workload.

## 8. Review submitted evidence

The recorded results must not be confused with new runs or production claims:

| Evidence | Previously reported result |
|---|---|
| Regular Java suite | 89 passing tests |
| Real MySQL integration suite | 14 passing tests |
| JavaScript lifecycle suite | 4 passing tests |
| Four official benchmark configurations | 200,000 successful measured operations, zero failures |
| Best observed throughput | 205.538 TPS at 10 workers |
| Large-data EXPLAIN | Three query plans documented |

The official benchmark predates later application changes; fresh installation
and benchmark checks should report their actual results rather than change
the historical evidence. Hardware and database settings affect throughput.

Read [final performance results](performance/final-large-scale-results.md),
[SQL analysis](sql-analysis.md), [final verification](final-verification.md),
[architecture](architecture.md), [API reference](api-reference.md), and
[assignment compliance](assignment-compliance.md).

For existing databases, recovery, detailed configuration and platform-specific
notes, see the [complete setup guide](setup-guide.md).

When finished, stop the application and close the terminal or remove its
database password and test/provisioning flags from the environment.
