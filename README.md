# SpendWise — Java Full Stack

The same SpendWise app and pages as the MERN version, on a Java and SQL stack.

| Part | Technology |
| --- | --- |
| Frontend | React 18 + Vite |
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Data JPA (Hibernate) |
| Database | MySQL, with the schema managed by Flyway |
| Tests | JUnit 5 + MockMvc (backend), Vitest (frontend) |

```
React page → /api (Vite proxy) → Spring controller → service → JPA repository → MySQL
```

## Presentation and video

- [Presentation slides (PowerPoint)](presentation/SpendWise-Presentation.pptx)
- [30-second video](presentation/SpendWise-Video.mp4)
- [Live website](https://spendwise-chandrusai.netlify.app)

## Run it

You need Java 21 or newer, Node.js 20 or newer, and MySQL installed (`brew install openjdk@21 mysql`).

First time only. This creates `backend/.env` with random secrets and a private MySQL for this project:

```bash
scripts/setup.sh
```

Optional demo account with four months of data (`demo@spendwise.app` / `Demo@1234`). Running it again resets only that account:

```bash
scripts/seed.sh
```

Then use two terminals:

```bash
scripts/api.sh
```

```bash
scripts/web.sh
```

Open http://localhost:5175. The API runs on port 8080.

If the MERN version is open in the same browser, logging in to one logs you out of the other, because browsers share
`localhost` cookies between ports. Use a private window for one of them.

## The database

`scripts/dev-db.sh` runs a separate MySQL on port **3307**, reachable from this computer only, with its files in `.mysql/`.
It never touches a MySQL server you already have.

```bash
scripts/dev-db.sh shell
```

```bash
scripts/dev-db.sh stop
```

**To use your own MySQL on port 3306 instead**, run this in it with a password you choose:

```sql
CREATE DATABASE spendwise CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'spendwise'@'localhost' IDENTIFIED BY 'choose-a-password';
GRANT ALL PRIVILEGES ON spendwise.* TO 'spendwise'@'localhost';
```

Put that password in `DB_PASSWORD` in `backend/.env`, and add the `DB_URL` line shown in `backend/.env.example`.
Flyway creates the tables on the next start.

| Table | Holds |
| --- | --- |
| `users`, `user_spend_categories` | Account, preferences and onboarding answers |
| `refresh_tokens` | Hashed login sessions |
| `transactions`, `categories` | Income, expenses and custom categories |
| `budgets` | Monthly limit per category |
| `subscriptions` | Recurring payments (tracking only) |
| `savings_goals`, `savings_contributions` | Goals and money set aside |
| `receipt_scans`, `receipt_items` | Scanned receipts waiting for review, or confirmed |
| `notifications` | Alerts |

To change the schema, add `V2__something.sql` next to `V1__init.sql`. Never edit a migration that has already run.

## Where things are

```
backend/src/main/java/com/spendwise/
  auth, user         register, login, sessions, profile, onboarding
  security           JWT cookies, CSRF check, rate limits, access rules
  transaction, budget, subscription, goal, receipt, notification
  report             all totals and charts (FinanceService)
  progress           streaks, badges, weekly challenge
  ai                 assistant and insights
  common, config     errors, dates, money, settings
backend/src/main/resources/db/migration/   SQL schema
frontend/src/                              React pages
```

## Tests

```bash
cd backend && JAVA_HOME=$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home ./mvnw test
```

```bash
cd frontend && npm test
```

Backend tests use an in-memory database, so your data is never touched.

## Importing statements

`/import` reads a PDF, Excel or CSV statement from a bank or Google Pay in the browser with PDF.js and SheetJS (`frontend/src/services/statement`), so the file and its password never reach the server. The server gets only the list of transactions: `POST /api/statements/check` suggests categories and finds duplicates without saving, and `POST /api/statements/import` saves the rows the user confirmed. A payment with the same UPI or bank reference is never imported twice.

After saving, the page shows advice for the statement's dates from `GET /api/ai/review` (`SpendingReview.java`). The same review, for the latest 90 days with transactions, is at the top of Insights and is what the assistant uses when nothing is recorded this month.

## Live updates and upcoming payments

A website can't read SMS, so the user's iPhone passes bank messages on. `/live` creates a private link (`POST /api/live/link`); an automation in the Shortcuts app posts each matching SMS to it (`POST /api/live/in/{secret}`). `BankAlert.java` reads completed debits and credits and ignores OTPs, requests, future and failed payments. The link can only add payments, can be replaced or turned off at any time, and only its hash is stored. Message text is never stored. Open pages check for new payments every 15 seconds.

`GET /api/dashboard/upcoming` lists subscriptions due soon plus monthly payments found in past transactions (`UpcomingService.java`). A bank payment that matches a subscription moves its due date on.

## Security

- Passwords are hashed with BCrypt. Login tokens are in HttpOnly cookies that page scripts can't read, and refresh tokens are rotated.
- Every change needs a CSRF token. Every query is limited to the logged-in user; a user id sent by the browser is ignored.
- Secrets are only in `backend/.env`, which git ignores.
- A scanned receipt is never saved as a transaction until the user confirms it. No real payments are made.
- The AI gets totals, category, budget and goal names, and the titles of the five largest recent expenses, never your name, email or ids.
  Without `OPENAI_API_KEY` nothing is sent, and built-in rules answer instead.


## Hosting

The website runs on **Netlify** (`netlify.toml`). The Java server and MySQL run on **Railway** (`Dockerfile`, `railway.json`).
Netlify passes `/api` on to Railway, so the browser only ever talks to one address.

Variables for the Java service on Railway (the database service is named `MySQL`):

| Variable | Value |
| --- | --- |
| `DB_URL` | `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true` |
| `DB_USER`, `DB_PASSWORD` | `${{MySQL.MYSQLUSER}}`, `${{MySQL.MYSQLPASSWORD}}` |
| `JWT_ACCESS_SECRET`, `JWT_REFRESH_SECRET` | Two new random values (`openssl rand -hex 32`), not the ones from your computer |
| `PROXY_SECRET` | Another random value; set the same one on Netlify |
| `CLIENT_URL` | Your Netlify address |
| `SECURE_COOKIES` | `true` |
| `UPLOAD_DIR` | `/data/receipts`, with a Railway volume mounted at `/data` |
| `OPENAI_API_KEY` | Optional |

Put the Railway address in `netlify.toml` in place of `RAILWAY-ADDRESS`. Don't create the demo account online: its password is public in this file.

## Differences from the MERN version

- MySQL tables replace MongoDB collections.
- Receipt text is read in the browser (Tesseract.js, files in `frontend/public/ocr`) and the server finds the shop, date, total and items in it.
