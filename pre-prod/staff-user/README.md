# pre-prod / staff-user

Loads the **staff plane** of the entitlements service from CSV into the pre-prod **entitlements** Postgres DB, as-is, ids included.
Tables, in load order (parents first; matches the service's Liquibase changesets 025-029):

| CSV (`source-of-truth/`) | Table | Key |
|---|---|---|
| `staff_module.csv` | `staff_module` | `id` |
| `staff_role.csv` | `staff_role` | `id` |
| `staff_role_module_permission.csv` | `staff_role_module_permission` (FK role, module) | `id` |
| `staff_role_directory_group.csv` | `staff_role_directory_group` (FK role) | `role_id` + `group_ref` |
| `staff_user_role.csv` | `staff_user_role` (FK role) | `id` |

CSV headers are the DB column names (a plain table export). Columns not listed in `StaffTables` are ignored, in particular
**not copied**: `created_at`, `updated_at` (DB sets `now()`), `created_by`, `updated_by`, `deleted_by`.
`is_active` / `is_deleted` are copied (defaults true / false when empty). CSV `NULL` becomes SQL NULL.

Rules: data writes only (guarded by `SqlGuard`); the tables must already exist. Safe to re-run: a row whose key is already in
the DB is skipped, never overwritten. All CSVs are validated first (types, duplicate keys, foreign keys to the CSVs or the DB);
nothing is written if that fails. Each table loads in one transaction.

## Run

```bash
cd pre-prod/staff-user
cp .env.example .env      # fill in ENTITLEMENTS_DB_* (git-ignored)
set -a; source .env; set +a

JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew clean build
java -jar build/libs/staff-user-preprod-0.0.1-SNAPSHOT.jar
```

It prints the DB URL and asks `Are you sure you want to run the script on this database? [y/N]` first, always. Then the menu:

```
 1) Check DB connection
 2) Dry run (writes nothing, reports what would be inserted)
 3) Actual run (writes to the entitlements database; asks you to type 'yes')
 0) Exit
```

Without the menu: `--check-connection`, `--dry-run`, `--load`; `--csv-dir=<folder>` (default `source-of-truth`).
