# ConsignDesk

A desktop Java application for the Group 15 consignor case. It connects to the supplied MySQL schema and sample data, keeps the source records intact, and gives the operator a clear route through placements, store sales, returns, receipt allocations and day-to-day reports.

## What is included

- Store and product catalogs
- New placement recording using historical agreed price, commission and due terms
- Sale and return recording with placement date and available-quantity checks
- Remittance allocations with sale-due, receipt consistency and same-store checks
- Desktop dashboard, searchable record listings, on-hand stock, sales, returns and remittance allocations
- The four member-owned case reports with inclusive date ranges, optional filters, minimum thresholds and filtered CSV export
- Prepared SQL statements and transactions for writes
- The exact starter schema and educational sample records supplied with the case

The app works with the initial case design. It does not silently redesign the instructor's schema. A normalized redesign can be supplied separately for the DB Design exercise.

## Prerequisites

- MySQL Server 8.0+ for the database
- Java 21 and Apache Maven 3.9+ only if building from source

The downloadable Windows app bundle includes its own Java runtime. It does not require Java or Maven to be installed on the demo computer.

## Set up the database

1. In MySQL Workbench, open `database/initial-schema-and-sample-data.sql`.
2. Run it once against a new MySQL instance. The script creates and populates `G15_consign`; it is intentionally not a reset script.
3. For normal use, create a limited app login in Workbench rather than putting the MySQL `root` password in the app:

   ```sql
   CREATE USER 'consigndesk'@'localhost' IDENTIFIED BY 'choose-a-strong-password';
   GRANT SELECT, INSERT ON G15_consign.* TO 'consigndesk'@'localhost';
   ```

4. Copy `config.properties.example` to `config.properties` and enter that username and password. Alternatively set `CONSIGNDESK_DB_URL`, `CONSIGNDESK_DB_USER`, and `CONSIGNDESK_DB_PASSWORD` in the environment.

## Build and run

On Windows, run `build.bat`, then double-click `run.bat` to open the desktop interface. The packaged `target/consigndesk-1.0.0.jar` is an executable Java archive with the MySQL driver bundled. Java must be installed on the computer running the JAR. GitHub Actions also builds a Windows app bundle with its own Java runtime, plus a launcher and configuration starter.

For the downloaded Windows ZIP, extract it, copy `config.properties.example` to `config.properties`, enter your MySQL credentials, then double-click `ConsignDesk.exe` or `run-windows-app.bat`. You do not need a separate Java installation for that bundle. The traditional terminal interface remains available with `java -jar target/consigndesk-1.0.0.jar --cli`.

## Demo on another PC

For a remote-control presentation, install and run both MySQL and ConsignDesk on the PC you will control. In Workbench on that PC, run the SQL setup script once, create the app login above, and set `config.properties` beside `ConsignDesk.exe` with:

```properties
db.url=jdbc:mysql://localhost:3306/G15_consign?serverTimezone=Asia/Manila&useSSL=false&allowPublicKeyRetrieval=true
db.user=consigndesk
db.password=the-password-you-chose
```

Start the MySQL service on that PC, then launch `ConsignDesk.exe`. Here, `localhost` means the computer running the app. The app and database can stay entirely on the demo PC; the controlling computer does not need MySQL, Java, or a copy of the database. Do not expose MySQL directly to the public internet.

```powershell
.\build.bat
.\run.bat
```

Or run directly:

```sh
mvn clean package
java -jar target/consigndesk-1.0.0.jar
```

## Case rules reflected in the app

- A placement is one store/product line; its saved terms remain historical facts, and lines sharing a delivery reference must agree on store and date.
- Sale price is the final per-unit price. The supplier due is `qty × sale price × (1 − commission / 100)`, rounded per sale line to two decimal places by MySQL.
- Sales and returns both reduce store-held stock. An event must be on or after placement; its recorded date cannot be earlier than its event date. Backdated entries are checked against the full dated movement history.
- Receipt allocations can only reference sales. They cannot exceed the outstanding supplier due. Allocations sharing a receipt must have a common date, payment mode, reference and store.
- Cash can have no payment reference. Bank transfers and checks require one.
- The dashboard does not infer an invoice due date or aging policy from `due_days`; it shows current sales and receipt activity and the derived supplier balance.
- The initial schema intentionally omits constraints that the case says the application must enforce. Writes are parameterized and grouped in transactions; no stored balances are kept.

## Notes for the DB Design exercise

The starter model is preserved so the project can be run as assigned. The schema still offers the normalization and subtype/lookup opportunities described in the case SQL. The database script records the application's detailed interpretation alongside its DDL. Keep any redesign in a separate migration/schema file so the original case remains reproducible.

## Project layout

```text
ConsignDesk/
  database/initial-schema-and-sample-data.sql
  src/main/java/ph/edu/ccim/consigndesk/Main.java
  config.properties.example
  build.bat
  run.bat
  run-windows-app.bat
```

## Credits

Built as a student project from the supplied Group 15 case narrative and database materials. Review the rules with the instructor before using it as evidence of full case coverage; the application scope follows the supplied initial schema and its stated rules.

