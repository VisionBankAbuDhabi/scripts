# pre-prod / file-management

Loads the file-management reference data from CSV into the pre-prod file-management Postgres DB, **as-is, ids included**:

| CSV (`source-of-truth/`) | Table |
|---|---|
| `file_schemas.csv` | `file_schemas` |
| `pdf_templates.csv` | `pdf_templates` |

Not copied: `created_at` / `updated_at` (the DB sets them to `now()`) and `registered_by` (the "created by"; left empty).
CSV `NULL` becomes SQL NULL.

Rules: data writes only (INSERT/SELECT, guarded in code by `SqlGuard`); the schema must already exist (tables created by the service).
Safe to re-run: a row whose `id` is already in the DB is skipped, never overwritten. A row whose `name` exists under a
different id is reported as a conflict and skipped (the run then exits non-zero). Each table loads in one transaction.

## Run

```bash
cd pre-prod/file-management
cp .env.example .env      # fill in FILE_MANAGEMENT_DB_* (git-ignored)
set -a; source .env; set +a

JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew clean build
java -jar build/libs/file-management-preprod-0.0.1-SNAPSHOT.jar
```

It prints the DB URL and asks `Are you sure you want to run the script on this database? [y/N]` first, always. Then the menu:

```
 1) Check DB connection
 2) Dry run (writes nothing, reports what would be inserted)
 3) Actual run (writes to the file-management database; asks you to type 'yes')
 0) Exit
```

Without the menu: `--check-connection`, `--dry-run`, `--load`. Also `--schemas-csv=<file>`, `--templates-csv=<file>`.

DB login needs only `INSERT`, `SELECT` (and `UPDATE`) on the two tables.
