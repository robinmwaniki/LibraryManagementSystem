# Library Management System

A Spring Boot + Thymeleaf library application for catalogue management, members, borrowing, returns, overdue tracking and reporting.

## Architecture

```mermaid
flowchart TD
    LIBRARIAN[Librarian / administrator] --> UI[Thymeleaf + Bootstrap UI]
    UI --> WEB[Spring MVC controllers]
    WEB --> SERVICE[Application services]
    SERVICE --> REPO[Spring Data JPA repositories]
    REPO --> DB[(PostgreSQL)]
    SERVICE --> MAIL[Optional overdue email reminders]
    MIG[Liquibase migrations] --> DB
```

The application is a single Spring Boot deployment. Controllers coordinate requests, services enforce library workflows, repositories persist domain records, and Liquibase manages schema changes.

## Technology

- Java 21 and Spring Boot 3.2
- Spring MVC, Thymeleaf and Bootstrap 5
- Spring Data JPA with **PostgreSQL 18**
- **Liquibase** versioned database migrations
- Spring Security with BCrypt password hashing
- Optional Spring Mail overdue reminders
- Docker and Docker Compose
- Maven

## Run with Docker (recommended)

1. Install Docker Desktop and start it.
2. Copy `.env.example` to `.env`.
3. Replace `LIBRARY_ADMIN_PASSWORD` and `DB_PASSWORD` with strong unique values.
4. Start the application:

```bash
docker compose up --build
```

The application is available at http://localhost:8080. PostgreSQL is exposed on localhost:5432 for local database tools. The database data is stored in the named Docker volume `postgres_data`.

To stop the services:

```bash
docker compose down
```

To also delete the local database volume and start with a completely fresh database (destructive):

```bash
docker compose down -v
docker compose up --build
```

## Deploy to Render (development/staging)

Render runs the application as a Docker Web Service and the database as a separate Render PostgreSQL instance. Do not deploy the local `docker-compose.yml` stack as a single Render service.

1. Create a PostgreSQL database in Render. Keep it in the same region as the web service so the application can use the database's **internal host**.
2. Create a Web Service connected to this repository and select the `develop` branch.
3. Set the runtime to **Docker** and use the repository-root `Dockerfile`.
4. Set the health check path to `/actuator/health`.
5. Add these environment variables to the web service:
   - `DB_URL`: `jdbc:postgresql://<INTERNAL_HOST>:5432/<DATABASE_NAME>?sslmode=require`
   - `DB_USERNAME`: the Render database username
   - `DB_PASSWORD`: the Render database password
   - `LIBRARY_ADMIN_USERNAME`: the initial administrator username
   - `LIBRARY_ADMIN_PASSWORD`: a strong, unique administrator password
   - `LIBRARY_NOTIFICATIONS_ENABLED`: `false` until SMTP is configured and tested
6. Deploy and inspect the service logs. Liquibase should apply the initial changesets before the application becomes ready.

Render supplies the `PORT` environment variable to web services. The application uses it automatically, while retaining `SERVER_PORT`/8080 as the local and Docker Compose fallback. The Spring Boot server binds to all interfaces by default.

Use the Render PostgreSQL **internal** host, not the public connection host, when the web service and database are in the same region. Keep database and administrator credentials in Render environment settings; never commit them to Git. Render web-service filesystems are ephemeral, so store persistent application data in a managed database or an appropriate persistent storage service rather than the container filesystem.

For this staging deployment, use a separate Render database from any future production database. Verify login, catalogue and member management, borrowing/returns, Liquibase startup, health checks, and data persistence before planning the AWS deployment.

## Run locally without Docker

Requirements: JDK 21, Maven, and PostgreSQL 18.

Create a database and user (or use your own credentials):

```sql
CREATE USER library WITH PASSWORD 'change-this-password';
CREATE DATABASE library_db OWNER library;
```

Set environment variables before starting the application. On Windows PowerShell:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/library_db"
$env:DB_USERNAME="library"
$env:DB_PASSWORD="change-this-password"
$env:LIBRARY_ADMIN_USERNAME="admin"
$env:LIBRARY_ADMIN_PASSWORD="replace-with-a-long-unique-password"
mvn spring-boot:run
```

Liquibase creates and versions the schema on startup. Hibernate runs in `validate` mode; do not use `ddl-auto=update` alongside Liquibase.

## Development sample data

Disposable sample records are available for local testing only. The seeder runs only when both the `dev` Spring profile and `library.sample-data.enabled=true` are active. The default profile and Render deployment do not enable it.

Start the local application with the dev profile after configuring a local PostgreSQL database and the normal administrator credentials:

PowerShell:
```powershell
$env:SPRING_PROFILES_ACTIVE="dev"
mvn spring-boot:run
```

Linux / macOS:
```bash
SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run
```

The seeder inserts ten example books with valid ISBNs, categories, shelf locations and copy counts. It also imports the ten fictitious member profiles returned by [JSONPlaceholder](https://jsonplaceholder.typicode.com/users). Existing books with the same ISBN and members with the same email are skipped; records are never overwritten or deleted. If JSONPlaceholder is unavailable, the book samples still load and member import is skipped.

JSONPlaceholder profiles are mock data, not real people. Sample members are created as library member records only; no login accounts or passwords are provisioned. An administrator can create a member portal account through the normal account-management workflow when needed. Email and SMS reminders are disabled for these sample members.

Do not activate the `dev` profile or enable sample data against a production database.

## Database migrations

Changelogs are stored in `src/main/resources/db/changelog`. Add a new, uniquely identified changeset for every schema change and never edit a changeset that has already been applied to a shared database.

The initial changelog creates the application's tables and indexes for a fresh PostgreSQL database. Liquibase records applied changes in `databasechangelog` and `databasechangeloglock`.

## Optional overdue email reminders

Configure `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, and set `LIBRARY_NOTIFICATIONS_ENABLED=true`. Reminders are rate-limited per borrowing record to at most one every 24 hours. Verify SMTP delivery before enabling this feature.

## Tests

```bash
mvn --batch-mode clean verify
```

The test profile uses an isolated in-memory H2 database and disables Liquibase; production and Docker use PostgreSQL with Liquibase.

## Security

- Set strong, unique administrator and database passwords in `.env`; never commit secrets.
- Authentication is required for management pages and API routes.
- Spring Security CSRF protection remains enabled.
- Use HTTPS and a secrets manager for network-accessible deployments.


## PostgreSQL backup and restore

The Docker Compose PostgreSQL service supports online custom-format backups. The scripts use the database container's configured credentials without putting passwords on the command line.

Run these commands from the repository root in WSL or Git Bash, with Docker Desktop running and the Compose stack started:

```bash
# Create a timestamped backup under backups/ (directory is git-ignored).
bash scripts/backup-postgres.sh

# Or choose an explicit destination.
bash scripts/backup-postgres.sh backups/pre-deployment.dump

# Restore into a new database without replacing the configured source database.
bash scripts/restore-postgres.sh backups/pre-deployment.dump library_restore_check

# Restore into the configured database only after reviewing the warning and typing RESTORE.
bash scripts/restore-postgres.sh backups/pre-deployment.dump
```

The restore script validates the archive, confirms the destination, creates a missing target database, and uses a single transaction with pg_restore --clean --if-exists. Treat restore as a destructive operation. Stop application writes or place the application in maintenance mode before restoring a live production database, then verify the restored data and application health before reopening traffic.

### Backup protection and recovery

- Backups are not stored in Git. The local backups/ directory and PostgreSQL dump extensions are ignored by Git.
- Restrict filesystem access, encrypt backup files at rest and in transit, and copy verified backups to a separate protected/off-site storage location.
- Keep database credentials in the environment/secrets manager. A database dump does not include the .env file, administrator credentials, SMTP credentials, or other deployment secrets.
- Docker named volumes provide persistence across container recreation; they are not independent backups and do not protect against volume deletion, host failure, ransomware, or operator error.
- Keep more than one dated backup, define retention and recovery-point objectives, and periodically test restoration into an isolated database.
- Never commit real database dumps or credentials to the repository.


## Error monitoring and operational logs

Sentry error reporting is optional. The application starts normally when SENTRY_DSN is blank. To enable it, create a Sentry Java/Spring Boot project and set SENTRY_DSN in your deployment environment or local .env file. Do not commit the DSN or other secrets. Configure SENTRY_ENVIRONMENT and SENTRY_RELEASE for each deployment.

The project uses structured JSON logs on stdout. Each request receives a validated X-Correlation-ID (or a generated UUID), which is returned in the response and included in the JSON log MDC. Forward container stdout to your log platform and retain the correlation ID when searching across log events.

Privacy defaults are intentionally restrictive: Sentry default PII collection is disabled, request bodies are not sent, request/user context and breadcrumbs are removed by the before-send filter, and free-form exception messages are redacted while exception types and stack frames remain. Do not add member details, credentials, session IDs, or payment data to log messages or custom Sentry tags/extras.

Actuator exposes health, info, metrics, and Prometheus metrics. The health endpoint is public but component details are hidden; the other actuator endpoints require authentication. No database URL, credentials, or detailed health information is exposed publicly.

### Verify Sentry delivery

Set SENTRY_DSN and temporarily set LIBRARY_OBSERVABILITY_TEST_ENDPOINT_ENABLED=true. Sign in as an administrator and send a CSRF-protected POST request to /api/diagnostics/sentry-test. The endpoint is absent by default, is administrator-only when enabled, and sends one generic controlled exception. Confirm it appears in the configured Sentry environment, then set the flag back to false and redeploy.

The Sentry Developer plan is free but has monthly event quotas. This project keeps performance tracing disabled by default and sends error events only; monitor usage and adjust SENTRY_ERROR_SAMPLE_RATE if needed. Events dropped after the free quota is reached are not queued for later delivery.


For Render deployments, add SENTRY_DSN (optional), SENTRY_ENVIRONMENT, SENTRY_RELEASE, SENTRY_ERROR_SAMPLE_RATE, and SENTRY_TRACES_SAMPLE_RATE as service environment variables. Leave the DSN empty to keep Sentry disabled. Also keep LIBRARY_OBSERVABILITY_TEST_ENDPOINT_ENABLED=false except during a controlled administrator-only delivery test.


## Catalogue caching and concurrent circulation

Catalogue search pages are cached in a bounded in-process Caffeine cache (maximum 500 keys, two-minute write TTL). Cache keys include the normalized search term, category, availability filter, and pageable/sort arguments. Distinct catalogue categories use a one-entry cache with a ten-minute TTL. Book create/update/delete operations evict both caches; borrowing, returns, and reservation/hold/expiry operations evict search results so availability never remains stale beyond a successful mutation. Cache statistics are available through the authenticated Actuator metrics endpoint. No Redis or distributed lock service is required.

Circulation writes use PostgreSQL row-level pessimistic locks inside service transactions. Borrowing locks the book row then the member row before checking available copies and active-loan limits. Returning and renewing lock the borrowing row first; return then locks the book row before restoring inventory. Reservation workflows lock the book row before reservation rows, and expiry processes book IDs in sorted order to keep lock acquisition deterministic. A database CHECK constraint also enforces total_copies >= 0 and 0 <= available_copies <= total_copies as a final inventory invariant.

Concurrent conflicts are intentionally rejected with a domain conflict/validation response after the lock is acquired; they do not retry silently or over-issue stock. Member loan limits are serialized by locking the member row before counting active loans, because a cross-row count cannot be enforced with a normal SQL CHECK constraint. These guarantees depend on PostgreSQL transactions and row locks; an in-memory cache is never used to decide inventory or borrowing eligibility.


## Notification channels and delivery configuration

Administrators can enable or disable email, SMS, and in-app reminders in **Settings → Notification channels**. A channel is delivered only when it is enabled globally and the member has opted in. SMS opt-in defaults to off; email and in-app preferences retain their existing defaults. Opt-outs are checked again before a queued delivery is retried.

Email uses the configured Spring Mail/SMTP connection. To enable scheduled reminders on Render or another deployment, configure these environment variables:

- `LIBRARY_NOTIFICATIONS_ENABLED=true` — enables the reminder and retry schedulers.
- `MAIL_HOST` — SMTP server hostname (for example, your email provider's SMTP host).
- `MAIL_PORT=587` — SMTP submission port using STARTTLS.
- `MAIL_USERNAME` — SMTP account username.
- `MAIL_PASSWORD` — SMTP password or provider-issued app password; store it as a secret.
- `MAIL_FROM` — optional sender address; defaults to `MAIL_USERNAME` when omitted.
- `LIBRARY_NOTIFICATIONS_FROM` is not required; the application reads the sender from `MAIL_FROM`.

The library-wide email channel must also be enabled in **Settings → Notification channels**, and each member must have email reminders enabled. SMTP settings alone do not override those preferences. Keep `LIBRARY_NOTIFICATIONS_ENABLED=false` until valid SMTP credentials and sender details are configured. The scheduler is disabled by default. Never commit SMTP credentials or app passwords to Git.

SMS uses a generic HTTPS bearer-token JSON adapter. Configure these environment variables when an SMS provider is available:

- `LIBRARY_NOTIFICATIONS_SMS_ENABLED=true`
- `LIBRARY_NOTIFICATIONS_SMS_ENDPOINT=https://your-provider.example/api/messages`
- `LIBRARY_NOTIFICATIONS_SMS_API_KEY=<secret>`
- `LIBRARY_NOTIFICATIONS_SMS_SENDER_ID=<approved-sender-id>`

The endpoint contract is `POST` JSON with `to`, `from`, and `message` fields and must return a successful 2xx response. Keep the API key in the deployment secret store. The application records separate email and SMS statuses, attempt counts, timestamps, and last errors; failed channels are retried independently up to the configured attempt limit and retry interval. A missing SMS provider does not block in-app or email delivery.


## Controlled online sample-data seeding

Sample books and fictitious JSONPlaceholder member records are disabled by default outside the
development profile. For a one-time test-data load into a non-production or explicitly approved
online test database, set both deployment environment variables:

- `LIBRARY_SAMPLE_DATA_ENABLED=true`
- `LIBRARY_SAMPLE_DATA_ALLOW_PRODUCTION=true`

The second flag is an explicit safeguard: outside the `dev` profile, the seeder does nothing
unless both flags are true. The operation is additive and idempotent: existing ISBNs and member
emails are skipped, and no existing records are updated or deleted. Imported members do not
receive login accounts or passwords; email and SMS reminders are disabled for them.

**Important:** These flags cause the seed to run at application startup. Enable them for one
deployment only, verify the application logs report the inserted/skipped counts, then immediately
remove both flags and allow the follow-up deployment to complete. Do not leave them enabled for
routine restarts. Never combine this with a production database unless the owner has explicitly
approved the data insertion.


## Optional digital-upload antivirus scanning

Digital uploads support the ClamAV TCP INSTREAM protocol. To enable scanning, provision a private ClamAV service reachable from the application and set:

- `LIBRARY_ANTIVIRUS_ENABLED=true`
- `CLAMAV_HOST=<private ClamAV hostname>`
- `CLAMAV_PORT=3310` (or the service's configured TCP port)
- `CLAMAV_TIMEOUT_MS=5000` (adjust to the private service's response time)

When enabled, each PDF/EPUB is scanned before it is written to private object storage. An infected file is rejected, and a scanner connection/protocol failure blocks the upload. When disabled or no scanner is configured, uploads continue without antivirus scanning and the application logs a warning. The current Render deployment does not have a ClamAV service configured, so do not set the enable flag until one is provisioned and network-restricted to the application.


## Licensed digital-title loans

Titles with `LIBRARY_LICENSED` or `LIBRARY_OWNED` rights require explicit per-title policy values when creating or updating the digital-title record:

- `loanPeriodDays`: 1–3650 days
- `maxConcurrentReaders`: 1–1000 simultaneous active loans

There are no implicit loan defaults. Borrowing is blocked until both values are configured, rights evidence is administrator-approved, and a verified PDF/EPUB is stored. The member loan API serializes allocation on the digital-title row, enforces the concurrent-reader limit, prevents duplicate active loans for the same member/title, and requires an active loan on every restricted content request. Returning a loan releases its reading place immediately; expired loans stop counting at their due time.

## Optional Google sign-in for digital readers

Google sign-in is disabled by default and does not affect password-based login. Enable it by configuring both environment variables on the application host:

- `GOOGLE_CLIENT_ID`
- `GOOGLE_CLIENT_SECRET`
- `LIBRARY_PUBLIC_BASE_URL` (set this to the public application origin, for example `https://library.example.com`)

Register this exact authorized redirect URI in the Google OAuth client:

`https://YOUR_PUBLIC_HOST/login/oauth2/code/google`

Replace `YOUR_PUBLIC_HOST` with the deployed application hostname. For local development, register `http://localhost:8080/login/oauth2/code/google` as an additional redirect URI.

The callback URL is derived from `LIBRARY_PUBLIC_BASE_URL`, so the configured public origin must match the deployed hostname and scheme. The integration requests only the OpenID Connect `openid`, `email`, and `profile` scopes. Google email verification is mandatory. New accounts receive digital-reader permissions only. Existing accounts are linked only when they are already enabled, email-verified, unlinked digital-reader accounts with the same verified email; staff and physical-member accounts are never auto-linked. Google subject identifiers are stored uniquely, while provider access tokens are not persisted.

Keep the client secret in Render environment variables or another secret manager. Never commit OAuth credentials. If either credential is absent, the Google button and OAuth client are not enabled and normal username/password login remains available.
