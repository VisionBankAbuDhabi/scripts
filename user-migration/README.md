# user-migration

One-off migration of users, roles and entitlements from the legacy MSSQL DB (PoB) into the new
**entitlements** and **identity** Postgres DBs. Steps and their order: see `MIGRATION_CHECKLIST.md`.

Rules the app enforces: the source DB is **read-only** (SELECT only); the destination DBs get **data writes only**
(INSERT/UPDATE, never schema changes or deletes). `--dry-run` writes nothing to the DBs and exports the rows it would write as one CSV per table into `dry-run-output/<timestamp>/` (override with `--dry-run-dir=<folder>`) for review; the CSVs contain personal data, so delete them afterwards.

## What you need on your machine

| Need | Detail |
|---|---|
| JDK 17 | `java -version` shows 17. (Gradle itself is not needed: the repo has `./gradlew`.) |
| Internet access, first build only | Gradle wrapper (services.gradle.org) and dependencies (Maven Central). After that, builds work offline from `~/.gradle`. |
| Network path to all 3 DBs | VPN / bastion / allow-listed IP for the MSSQL source and both Postgres DBs. Check with `nc -vz <host> <port>`. |
| 3 DB logins (least privilege) | See below. An actual run **refuses to start** if a login is over-privileged (a dry run only warns). |
| Input files | CSV or XLSX for steps 1, 2, 3 (templates in `source-of-truth/`). |
| An interactive terminal | The app asks `Are you sure you want to run the script on these databases? [y/N]` before touching anything. |

### DB logins

- **Source (MSSQL):** member of `db_datareader` only. Not `db_owner`, `db_datawriter`, `db_ddladmin`, `sysadmin`; no INSERT/UPDATE/DELETE/ALTER/CREATE. Prefer a read replica or snapshot.
- **Entitlements and identity (Postgres), each:** `INSERT`, `UPDATE`, `SELECT` on the tables (+ `USAGE` on sequences). Not superuser, not the owner of the tables, no `CREATE` on the database or any schema (`REVOKE CREATE ON SCHEMA public FROM PUBLIC` if needed).

## One-time setup

```bash
cd user-migration
cp .env.example .env      # fill in URLs, usernames, passwords (the file is git-ignored)
set -a; source .env; set +a
```

Keep every value in `.env` in **single quotes** (`KEY='value'`): the file is run by the shell, so the `;` in the
MSSQL URL or a `$`, `!`, `&` in a password would otherwise break it (`parse error near ';'`).
Env vars must be set in every new terminal (or re-run the `source` line).

## Build

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew clean build
```

## Run

### The menu (recommended)

Run it with no `--steps` and it asks what to do. Use the jar or `--console=plain` so the prompts show correctly:

```bash
./gradlew --console=plain bootRun
# or: java -jar build/libs/user-migration-0.0.1-SNAPSHOT.jar
```

```
 1) Check DB connection: source (legacy MSSQL)
 2) Check DB connection: destination (entitlements + identity)
 3) Dry run (writes nothing, exports the rows as CSV files for review)
 4) Actual run (writes to the destination databases)
 0) Exit
```

In the menu the input files are not typed: they are always read from `source-of-truth/` by fixed name (`modules`, `module-map`, `roles`, `role-permissions`, `cifs` (optional: when missing or empty, every legacy customer is used), `nationality-master`, as `.csv` or `.xlsx`, or the same name with `-template`, e.g. `cifs-template.csv`; the plain name wins if both exist). The step shows the files it found and asks `[Y/n]`; a missing required file sends you back to the menu. Copy the `*-template.csv` files there as a starting point.

Options 1 and 2 report the connection (database, login, server version), read access to every legacy table used, INSERT/UPDATE access on every destination table and USAGE on the user-id sequence. Option 3 asks which steps to run and for their input files. Option 4 opens a sub-menu with one entry per step, done strictly in order: only the next unfinished step can be started (later ones show as locked), each step asks for its own input files and a typed `yes`, and a failed step stays the next one. Progress is tracked for the current session only; steps are idempotent, so after a restart you can redo earlier ones. Before **any** run, from the menu or the command line, both databases are checked again and the run is refused if a connection check fails. An **actual** run is also refused if a login is over-privileged; in a **dry run** that is only printed as a warning, since nothing is written. `--check-connections` runs only the checks.

### Command line

Always start with `--dry-run`, then run for real. Examples (step inputs are options):

```bash
# 1. modules
./gradlew bootRun --args="--steps=1 --modules-file=/path/modules.csv --dry-run"
# 2. bank limits
./gradlew bootRun --args="--steps=2 --module-map-file=source-of-truth/module-map.csv --dry-run"
# 3. default roles + permissions (either file alone is fine)
./gradlew bootRun --args="--steps=3 --roles-file=/path/roles.csv --role-permissions-file=/path/perms.csv --dry-run"
# 4. migrationUserRole per CIF
./gradlew bootRun --args="--steps=4 --cifs-file=/path/cifs.csv --dry-run"
# 5. corporate limits, users, user limits (also needs --nationality-file=source-of-truth/nationality-master.csv)
./gradlew bootRun --args="--steps=5 --cifs-file=/path/cifs.csv --module-map-file=source-of-truth/module-map.csv --dry-run"
# 6. authority matrix (approval chains per amount band)
./gradlew bootRun --args="--steps=6 --cifs-file=/path/cifs.csv --module-map-file=source-of-truth/module-map.csv --dry-run"
```

Remove `--dry-run` for the real run. Or run the built jar: `java -jar build/libs/user-migration-0.0.1-SNAPSHOT.jar --steps=...`.
With no `--steps` nothing runs and the step list is printed. Steps run in order and stop at the first failure; they
are safe to rerun.

## Local test DBs (docker)

To try the dry run without the real destination servers, `local-dev/` starts a throwaway Postgres 16 with two databases
(`entitlements`, `identity`), the tables the migration writes, a non-owner `migrator` login, and the module / role /
role-permission rows loaded from the `source-of-truth/*-template.csv` files. It is for local testing only; the app itself never
creates schema. Source (MSSQL) still comes from your `.env`.

```bash
docker compose -f local-dev/docker-compose.yml up -d
set -a; source .env; source local-dev/destination.env; set +a   # destination vars now point at localhost:5433
```

Then start the app and use menu 2 (check) and 3 (dry run). Reset everything with
`docker compose -f local-dev/docker-compose.yml down -v`. The tables are inferred from the code, so their types may
differ slightly from the real ones; a real run must still be rehearsed against a real (UAT) database.

## Before a real run

- The y/N prompt shows the three DB hosts: check they are the intended environment. Anything but `y` aborts.
- Take a backup/snapshot of both destination DBs; agree a rollback plan (the tool cannot delete).
- Run the same files on staging first.
- Keep `.env` and the input files out of git (they can hold credentials / customer data).
