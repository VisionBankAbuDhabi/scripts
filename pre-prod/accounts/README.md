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
