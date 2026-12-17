# User migration checklist (legacy PoB/AION → VB 2.0)

Each numbered step in **Migration steps** is one class in `io.visionbank.usermigration.steps`
(run in order, one at a time or all). Steps marked `TBD` need information we don't have yet.

Run: `./gradlew bootRun --args="--steps=all --dry-run"` or `--steps=2,5` (numbers below).
`--dry-run` reads the legacy DB but writes nothing to the new DBs: every row that would be upserted is exported to a CSV file per table (`<db>.<table>.csv`) in `dry-run-output/<timestamp>/` (or `--dry-run-dir=<folder>`). Review the CSVs, then rerun without `--dry-run` for the real migration (it regenerates the rows; random `user_handle`s differ between runs, and `user_id`s match only if nobody else used `user_id_seq` in between). The CSVs hold personal data: git-ignored, delete after review. All migrated entitlements rows get `created_by = migratedvb2`. Nothing runs without `--steps`.

Hard rules (enforced in code, see `db/`):
- Source MSSQL: **SELECT only**. Destinations (two Postgres DBs, **entitlements** and **identity**): **INSERT/UPDATE only, no schema change**.
- Entitlements DB holds modules, roles, permissions, limits, auth-matrix. Identity DB holds users.
- A transaction cannot span the two destination DBs, so steps that write to both (step 5) must be safe to rerun.

---

## 0. Before anything runs
- [ ] Start the app with no `--steps` (menu) and run **1) check source** and **2) check destination**: all lines must say ok before any dry or actual run (they are also re-checked automatically before every run)

- [ ] New Postgres schema is final and deployed (by the schema owner, not by this tool)
- [ ] Source login is `db_datareader` only (read replica/snapshot if available)
- [ ] Entitlements AND identity logins each have only `INSERT, UPDATE, SELECT` (+ sequence `USAGE`); don't own tables; no `CREATE` on schema/db
- [ ] Env vars set: `BOPORTAL_DB_*` (source), `MIGRATION_ENTITLEMENTS_DB_*` and `MIGRATION_IDENTITY_DB_*` (each `_URL`, `_USERNAME`, `_PASSWORD`)
- [ ] **Id-map / checkpoint storage decided.** The tool can't create tables, so either DBAs pre-create a `migration_id_map` (+ reject log) table in the new DB, or we keep checkpoints/rejects on local disk
- [ ] Backup / snapshot of BOTH destination DBs taken; rollback plan agreed (what "undo" means with insert/update-only access)
- [ ] Maintenance window / freeze on legacy writes agreed for the final run
- [ ] Rehearsal run on a staging copy of both DBs, with `--dry-run` first, then a real run
- [ ] Startup checks pass: base-URL-style confirm prompt (shows both DB hosts), then `SafetyPreflight`

## Migration steps (chronological)

### 1. Populate the new modules (per VB 2.0) — entitlements DB
- [ ] Module catalogue defined (list of modules, which are account-based)  `TBD`
- [ ] Input file prepared (.csv/.xlsx, Module entity columns; see `source-of-truth/modules-template.csv`)
- [ ] Dry run: `--steps=1 --modules-file=<file> --dry-run` validates the file with no write
- [ ] Real run: `--steps=1 --modules-file=<file>` (one transaction, upsert on id)
- [ ] Verify: module count and keys match the VB 2.0 spec

### 2. Bank limits — entitlements DB (right after the modules)
Run: `--steps=2 --module-map-file=<legacy-to-new module map>`. Reads legacy `ENT_GLOBAL_LIMIT` (the module id is in the row; slug via `ENT_MODULE`, then the module map to the new module id) and writes `app_limits` rows with entity_type `bank`, entity_id `bank`, no cif. Each legacy row gives a `daily_total` (min_limit, max_limit, max_transactions = max_allowed_transactions) and a `per_transaction` row (min 1, max = transaction_limit), USD, amounts copied unchanged (whole units).
- [ ] Step 1 done (modules exist; the three bank-limit modules are found by slug)
- [ ] Bank limits are set **only** for Other Bank Transfer (`other_bank_transfer`), Bulk Transfer Template (`bulk_transfer_template`) and Deposit Creation (`deposits_creation`); legacy limits on any other module are ignored (counted). Slugs in `UserMigrationSettings.BANK_LIMIT_MODULE_SLUGS`
- [ ] Module map covers those three modules (legacy slugs `transfer_management-international_bank_transfer`, `transfer_management-bulk_payment`, `deposit-account`)
- [ ] Dry run: `--steps=2 --module-map-file=<f> --dry-run` exports `entitlements.app_limits.csv`; review it
- [ ] Verify: 2 rows (daily_total, per_transaction) per bank-limit module found in legacy

### 3. Populate default roles and related permissions — entitlements DB
- [ ] Step 1 done first (permissions reference modules)
- [ ] Default role list defined, including the **default CSA role**  `TBD` (`roles.csv`: name, type, cif blank = default role; see `source-of-truth/roles-template.csv`)
- [ ] Permission matrix defined  `TBD` (`role-permissions.csv`: role_name/role_id, module_slug/module_id, permission as 1..7 or view/initiate/approve/all; see `source-of-truth/role-permissions-template.csv`)
- [ ] Dry run: `--steps=3 --roles-file=<f> --role-permissions-file=<f> --dry-run` validates both files (names, slugs, ids resolve) with no write
- [ ] Real run: same without `--dry-run` (one transaction, roles first, upsert on id). Either file can be passed alone
- [ ] Verify: every default role has the expected permission set

### 4. One `migrationUserRole` per CIF — entitlements DB
- [ ] Steps 1 and 3 done (modules exist; template role `84ac05a7-8f06-4cef-9bbb-dd5bfd80783e` is in `app_role`)
- [ ] CIF list prepared as a CSV/XLSX with one column `cif`; **optional**: if the file is missing or has no rows, steps 4, 5 and 6 use ALL customers of the legacy `CUS_CUSTOMER` table (`rim_no`, not soft-deleted). Otherwise (text, keep leading zeros); source of truth `TBD` (see `source-of-truth/cifs-template.csv`)
- [ ] Fixed values reviewed in `steps/MigrationRoleSettings.java`: name `migrationUserRole`, template role id, type `admin_user`, status `ACTIVE`, permission 7
- [ ] Dry run: `--steps=4 --cifs-file=<f> --dry-run` shows roles to create and permission rows, writes nothing
- [ ] Real run: same without `--dry-run`. Per CIF: one `app_role` row (id derived from cif + name), plus `role_module_permission` = 7 (view+initiate+approve) on every **live and active** module (`is_active` and not `is_deleted`)
- [ ] Rerun is safe and picks up modules added since
- [ ] Per-account access for account-based modules (all accounts of the CIF): not done by this step; table and account source `TBD`
- [ ] Verify: #roles = #CIFs; each role has one permission row per live module; spot-check one CIF

### 5. Corporate limits, users and role assignment — entitlements DB and identity DB
Run: `--steps=5 --cifs-file=<same file as step 4> --module-map-file=<legacy-to-new module map>` (sample: `source-of-truth/module-map.csv`, built from `oldModuleToNewModule.xlsx`; the xlsx must be saved as a normal Excel Workbook, not Strict Open XML). Per CIF: legacy customer by `CUS_CUSTOMER.rim_no`, then its users via `ENT_USER_CUSTOMER`. Each CIF is written in two transactions, identity then entitlements (none spans both DBs); ids are derived, so reruns update the same rows. Run it before go-live (a rerun overwrites profile fields).
- [ ] Steps 1 to 4 done: modules exist, default CSA role exists (`app_role`: cif null, type `corporate_super_user`), every CIF has its `migrationUserRole`
- [ ] **Corporate limits first, per CIF** (before its users): legacy `ENT_CORPORATE_LIMIT` for the CIF's customer (module id in the row, slug via `ENT_MODULE`, then the module map). `app_limits` rows with entity_type `corporate`, entity_id = cif, cif = cif; daily_total and per_transaction rows as for the bank. Set for every legacy module that is in the module map (6 modules, confirmed enough); legacy modules not in the map are skipped and counted
- [ ] DB grants: identity login can `SELECT nextval` on `user_id_seq` (USAGE on the sequence); sequence name overridable with `migration.user-id.sequence`
- [ ] **Dry run first** (`--dry-run`): writes nothing and does not advance the sequence; the summary lists counts per status/state and **every distinct legacy status found**
- [ ] Review the dry-run summary against `steps/UserMigrationSettings.java`: ACTIVE_STATUSES (`active`) and PENDING_STATUSES (`pending, invited, new, unverified`) are guesses; any other legacy status is treated as blocked (SUSPENDED)  `CONFIRM`
- [ ] Same email = same customer: a user whose email already has an identity created by this migration (earlier CIF, earlier run, or earlier in this run) gets **no new `customer_identity`**, only a `membership` for the new CIF linked to that identity (its `customer_ref` and `user_id`). Within one CIF a second user with the same email is ignored. Users without an email are never merged; identities not created by the migration are not checked.
- [ ] Identity DB per user: `customer_identity` (customer_ref = the legacy user id (copied as is); user_id `U-` + 6 digits from the sequence; random 32-byte user_handle), `membership` per (cif, user), no password credentials are migrated (users get an activation link; TOTP/passkeys/devices not migrated)
- [ ] Status mapping as agreed: active -> ACTIVE/ACTIVE; never logged in -> PROSPECT/PENDING_ACTIVATION; suspended at one cif -> ACTIVE/SUSPENDED; blocked everywhere -> SUSPENDED/SUSPENDED; locked -> ACTIVE/LOCKED; deleted at a cif -> ACTIVE/DELETED (+ deleted_at/by)
- [ ] `membership.roles`: `corporate_super_admin` for CSA, `migrationUserRole` for others  `CONFIRM` (the CSA app role type is `corporate_super_user`; different strings, as given)
- [ ] Entitlements per user and CIF: `user_app_role` (`ENT_USER.is_super_admin` = true -> default CSA role, else that CIF's `migrationUserRole`; user_id = customer_ref) and `permission_unit` per live active module, permission 7, `has_all_account_access` true for account-based (`access_type = account`) else false. Not written for DELETED memberships  `CONFIRM`
- [ ] User limits (same loop, entitlements DB `app_limits`, in the same transaction as user_app_role/permission_unit): legacy `ENT_USER_LIMIT` -> `ENT_USER_ACCESS_PROFILE.user_id` for the user, `ENT_USER_LIMIT_DETAIL` rows, module via `module_permission_id` -> `ENT_MODULE_PERMISSION.module_id` -> `ENT_MODULE.slug` -> new module id from the module map. Each legacy row gives two rows, entity_type `user`, entity_id = customer_ref, cif, currency USD: `daily_total` (min_limit, max_limit, max_transactions = max_allowed_transactions) and `per_transaction` (min 1, max = transaction_limit). reset_counter_days etc. ignored. Amounts are whole USD in legacy and copied as they are (confirmed, no unit conversion)
- [ ] **CSA users** (`ENT_USER.is_super_admin`): their own legacy limits are not used; the CIF's corporate limits (same rows as above, module map applies) are copied as their user limits, entity_type `user`, entity_id = customer_ref
- [ ] Limit rows skipped and counted in the report: no resolvable module, legacy module not in the module map, daily count too large; duplicates for one user+module keep the latest. Not written for DELETED memberships
- [ ] Open mapping choices to confirm: `email_verified_at`/`phone_verified_at` left empty (no legacy data); passport: `passport_no` -> `document_number` and `national_id_number`, `passport_issue_date` -> `issue_date`, `passport_expiry` -> `expiry_date`, `passport_nationality` -> country id from the nationality master; without a passport number, `national_id` -> `national_id_number` only if it has no letters and starts with 784 (Emirates ID); `national_id_expiry` is ignored; phone numbers made E.164 assuming UAE (+971) for local numbers; users with no name at all are skipped and counted; a missing email is NOT a reason to skip (stored empty and counted); the legacy middle name is appended to first_name; user soft-deleted in legacy -> SUSPENDED
- [ ] Verify: user count per CIF matches legacy (minus reported skips); every user has a membership and a user_app_role; unknown/duplicate CIFs and skipped users reviewed

### 6. Auth-matrix
Run: `--steps=6 --cifs-file=<same CIF file> --module-map-file=<module map>`. Needs steps 1, 3, 4 and 5 (in a dry run: in the same run).
- [ ] Only modules with `is_authority_matrix_enabled` that map to a legacy module in the module map; others are skipped
- [ ] Per CIF and module: one `authority_matrix`; each legacy scenario (`ENT_AUTHORITY_MATRIX_SCENARIO`, not deleted) -> one `authority_matrix_scenario` (min/max copied, USD, hierarchy SEQUENTIAL/PARALLEL -> sequential/parallel, `total_approval_levels` = `required_approvals` = number of levels with approvers)
- [ ] Approvers -> `authority_matrix_scenario_group`, one row per level and type: ANY -> `any` (no ids); USER -> `users` with the user's new `customer_ref` (the identity they were migrated or email-linked to); ROLE -> `roles` with the CIF's `migrationUserRole` id; levels copied
- [ ] Skipped and counted: scenarios with min and max not set (or no min), min above max, overlapping an earlier band (the new table forbids overlaps), unknown hierarchy (left empty), approver users that were not migrated
- [ ] Verify: scenarios per CIF and module match legacy (minus reported skips); every `users` group lists real `customer_ref`s

## After the run

- [ ] Reconciliation report: row counts per table, sums of limits, per-CIF user/role counts, sampled diffs
- [ ] Reject/skip log reviewed and signed off
- [ ] Re-run is a no-op (idempotency check): second run inserts nothing new
- [ ] Final delta run (rows changed since the rehearsal) inside the freeze window
- [ ] Smoke test in VB 2.0: log in as a migrated CSA user and a migrated corporate user
- [ ] Sign-off, then retire the migration credentials and revoke the destination write grants

## Open questions

1. ~~AION DB~~: not needed; bank, corporate and user limits all come from the legacy tables (ENT_GLOBAL_LIMIT, ENT_CORPORATE_LIMIT, ENT_USER_LIMIT).
2. Where does the CIF source-of-truth list come from?
3. How is a CSA user identified in the legacy data?
4. Which modules are "account-based", and where do a CIF's accounts come from?
5. Soft-deleted legacy rows: migrate or skip?
6. Schema prefix of the legacy tables (`dbo`?), and the new Postgres DDL.
7. Where do the id-map and reject log live, given the destinations can't get new tables from this tool?
8. Is the identity DB also Postgres, and which new tables hold users (and their details)?
