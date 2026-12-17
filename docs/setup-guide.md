# Setup and Demonstration Guide

This guide describes fresh repository setup only. It does not execute database
migrations or provisioning automatically.

## Prerequisites

- Java 17 JDK.
- Maven 3.9 or compatible.
- MySQL 8.4 or another compatible MySQL 8 server.
- A MySQL client with `SOURCE` support.
- PowerShell on Windows or the equivalent shell on another platform.

## Clone

```powershell
git clone <repository-url>
cd Multi-Threaded-Banking-Transaction-Processing-System
```

## Create databases

Use separate databases for normal development and opt-in MySQL tests:

```sql
CREATE DATABASE banking_db;
CREATE DATABASE banking_test_db;
```

Never run integration tests or benchmarks against `banking_db` if it contains
real or irreplaceable records.

## SQL execution order

For a fresh development database:

```text
mysql> USE banking_db;
mysql> SOURCE database/schema.sql;
mysql> SOURCE database/indexes.sql;
mysql> SOURCE database/sample-data.sql;
```

For an existing database, apply migrations explicitly after selecting the
correct database:

```text
mysql> USE banking_db;
mysql> SOURCE database/transaction_attempts_migration.sql;
mysql> SOURCE database/admin_users_migration.sql;
mysql> SOURCE database/customer_users_migration.sql;
mysql> SOURCE database/reporting_indexes_migration.sql;
```

Repeat migrations on `banking_test_db` only after explicitly selecting that
database. Do not execute the cleanup or benchmark scripts during setup.

The main schema already includes the seven authentication/report tables.
Migrations are safe, repeatable upgrade scripts for initialized databases.

## Database credentials

Use a secure terminal prompt rather than putting passwords in source files:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_db'
$env:DB_USERNAME = 'root'
$securePassword = Read-Host 'MySQL password' -AsSecureString
$env:DB_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password
```

For integration tests, set `DB_URL` to `banking_test_db`. The test database
guard rejects any URL that does not select `banking_test_db`.

## Database-backed administrator provisioning

Provisioning is disabled by default. Apply `admin_users_migration.sql` first,
then set all administrator values and start the application once:

```powershell
$env:ADMIN_BOOTSTRAP_ENABLED = 'true'
$env:ADMIN_USERNAME = 'demo-admin'
$secureAdminPassword = Read-Host 'Administrator password' -AsSecureString
$env:ADMIN_PASSWORD = (New-Object System.Net.NetworkCredential('', $secureAdminPassword)).Password
$env:ADMIN_FULL_NAME = 'Demonstration Administrator'
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_db'

& mvn -f backend/pom.xml spring-boot:run
```

The password must be at least 12 characters. Existing usernames are preserved
by the idempotent initialization service.

After confirming the account, stop the application, set
`ADMIN_BOOTSTRAP_ENABLED=false` and restart normally.

## Customer provisioning

Customer provisioning requires a customer that already exists in the selected
database. Sample IDs are `CUST-1001`, `CUST-1002` and `CUST-1003`.

Set the customer-specific environment variables for one customer:

```powershell
$env:CUSTOMER_BOOTSTRAP_ENABLED = 'true'
$env:CUSTOMER_BOOTSTRAP_CUSTOMER_ID = 'CUST-1001'
$env:CUSTOMER_BOOTSTRAP_USERNAME = 'demo-customer-1001'
$secureCustomerPassword = Read-Host 'Customer password' -AsSecureString
$env:CUSTOMER_BOOTSTRAP_PASSWORD =
  (New-Object System.Net.NetworkCredential('', $secureCustomerPassword)).Password
```

Apply `customer_users_migration.sql`, start the application once, then disable
bootstrap. Repeat for a second existing customer only if needed. The service
does not overwrite an existing credential mapping or create a customer.

The project owner reports that `bank-admin`, `customer1` and `customer2` now
exist in `banking_db`. Independent AI re-verification was not performed.

## Running with Maven

Portable command if Maven is on `PATH`:

```powershell
mvn -f backend/pom.xml spring-boot:run
```

Machine-specific Maven executable example:

```powershell
& 'D:\apache-maven-3.10.2-bin\apache-maven-3.10.2\bin\mvn.cmd' `
  -f .\backend\pom.xml spring-boot:run
```

Do not assume the absolute path from this repository will exist on another
machine.

Open:

- `http://localhost:8080/login.html`
- `http://localhost:8080/customer.html`
- administrator dashboard at `http://localhost:8080/`

## Packaging and executable JAR

```powershell
mvn -f backend/pom.xml -DskipTests package
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_db'
$env:DB_USERNAME = 'root'
$securePassword = Read-Host 'MySQL password' -AsSecureString
$env:DB_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password
java -jar backend\target\banking-backend-0.0.1-SNAPSHOT.jar
```

## Regular tests

```powershell
mvn -f backend/pom.xml test
```

The 89-test regular suite passed in the final verification evidence.

## Opt-in MySQL integration tests

Use only a prepared, dedicated `banking_test_db`. Set credentials securely,
enable the integration flag and run the named classes:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/banking_test_db'
$env:DB_USERNAME = 'root'
$securePassword = Read-Host 'MySQL test-database password' -AsSecureString
$env:DB_PASSWORD = (New-Object System.Net.NetworkCredential('', $securePassword)).Password
$env:DB_INTEGRATION_TESTS = 'true'

& mvn -f backend/pom.xml `
  '-Dtest=MySqlCustomerOwnershipIT,MySqlTransactionRollbackIT,MySqlConcurrentTransactionIT,MySqlExecutorSaturationIT,MySqlReportsIT' `
  test
```

The suite includes 14 integration tests. The database guard rejects
`banking_db` and verifies `SELECT DATABASE()` before fixtures are created.

Do not rerun benchmarks or integration tests merely for this documentation
phase.

## Demonstration setup

1. Prepare `banking_db` and run the schema and migrations.
2. Load `database/sample-data.sql`.
3. Provision one administrator account.
4. Provision `CUST-1001` and `CUST-1002` in separate application runs.
5. Disable both bootstrap flags.
6. Restart the application.
7. Demonstrate administrator login and report pages.
8. Demonstrate customer login for `CUST-1001`.
9. Demonstrate a transfer from `ACC-1001` to `ACC-1002`.
10. Attempt to use `ACC-1002` as the source under the `CUST-1001` login and
    confirm server-side rejection.

No passwords are included in this guide. Actual provisioning and browser
acceptance remain pending until performed manually.
