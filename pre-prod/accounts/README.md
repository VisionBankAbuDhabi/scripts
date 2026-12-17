# pre-prod / accounts

Loads accounts-service reference data from CSV into the pre-prod **accounts** Postgres DB, as-is, ids included.

| CSV (`source-of-truth/`) | Table | Key |
|---|---|---|
| `gl_code_config.csv` | `gl_code_config` | `id` (VARCHAR, string UUID) |

CSV headers are the DB column names. **Not copied:** `created_at`, `updated_at` (DB sets `now()`), `created_by`, `updated_by`,
`deleted_by`. `is_active` / `is_deleted` are copied (defaults true / false when empty). CSV `NULL` becomes SQL NULL.

Rules: data writes only (`SqlGuard`); the table must already exist. Safe to re-run: a row whose `id` is already in the DB is
skipped, never overwritten. The CSV is validated first (types, duplicate ids); nothing is written if that fails.

To dump another accounts table later, add a `TableSpec` to `AccountTables` (list parents before children) and drop its CSV in `source-of-truth/`.

## Run

```bash
cd pre-prod/accounts
cp .env.example .env      # fill in ACCOUNTS_DB_* (git-ignored)
set -a; source .env; set +a

JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew clean build
java -jar build/libs/accounts-preprod-0.0.1-SNAPSHOT.jar
```

Prints the DB URL and asks `Are you sure you want to run the script on this database? [y/N]` first, always. Then the menu:
1) check DB connection, 2) dry run, 3) actual run (type `yes`), 0) exit.
Without the menu: `--check-connection`, `--dry-run`, `--load`; `--csv-dir=<folder>` (default `source-of-truth`).

## Dry run output and local test DB

A dry run writes nothing to the database. It exports the rows that **would be inserted** as CSV files, one per table
(`<table>.csv`, same shape as the source CSVs; `created_at` / `updated_at` are the time of the dry run), into
`dry-run-output/<timestamp>/` (git-ignored), or into `--dry-run-dir=<folder>`. The logs print the folder.

To try it without the real database, `local-dev/` starts a throwaway Postgres on port 5434 with the table(s) this loader expects
(a non-owner `loader` login, no schema rights; the app itself never creates schema):

```bash
docker compose -f local-dev/docker-compose.yml up -d
set -a; source local-dev/destination.env; set +a
java -jar build/libs/accounts-preprod-0.0.1-SNAPSHOT.jar --dry-run      # answer y to the target question
```

Reset with `docker compose -f local-dev/docker-compose.yml down -v`. The local table definitions are inferred from the loader's
column list, so check the real schema before a real run.
