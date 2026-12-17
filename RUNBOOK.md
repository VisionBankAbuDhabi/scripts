# How to run the scripts: step-by-step guide (no background needed)

This guide covers three groups of scripts. Each one has a **practice mode (dry run)** and a **real run**.

| Group | What it does | Where it lives |
|---|---|---|
| **A. Notification templates** | Uploads email templates to the notification service | `notification-service/` |
| **B. Pre-prod data loaders** (3 of them) | Copies reference data from CSV files into the pre-prod databases | `pre-prod/accounts`, `pre-prod/file-management`, `pre-prod/staff-user` |
| **C. User migration** | Copies users from the old system into the new system | `user-migration/` |

> **Golden rules**
> 1. **Always do the dry run first.** Never do a real run unless the owner has told you "go".
> 2. Read the web address / database name the program prints and answer `y` only if the owner confirmed it is the right one.
> 3. Never share, paste, email or commit passwords, tokens or the `.env` files.
> 4. If anything says `FAIL`, `Stopped`, `Error` or you are unsure: **stop**, copy the full text from the terminal and send it to the owner. Stopping is always safe.
> 5. Never edit a database by hand.

"The owner" below means the person responsible for this migration. Fill in their name or channel here: ____________________

---

## 0. One-time setup (do once per computer)

1. Open the **Terminal** app.
2. Go to the project folder (the folder that contains `notification-service`, `pre-prod` and `user-migration`):
   ```bash
   cd /Users/sanskargoel/Documents/vb_repos/scripts
   ```
3. Check the tools:
   - Python 3.9 or newer (for group A): run `python3 --version`.
   - Java 17 (for groups B and C): run `java -version`. It should say 17.
   - Docker Desktop (only for **practice runs** of groups B and C, see below): open it and wait until it says it is running.
4. For group A only, run the setup once:
   ```bash
   ./setup.sh
   source .venv/bin/activate
   ```

---

## A. Notification templates

**What it does:** creates the email templates in the notification service through its web API. There are three scripts that read different template files:

| Script | Uploads | File used |
|---|---|---|
| `upload_templates.py` | the general templates | `notification-service/sourceData/email_templates_final.csv` |
| `upload_cob_templates.py` | the corporate-onboarding (COB) templates | `notification-service/sourceData/cob_email_templates_final.csv` |
| `upload_all_templates.py` | all templates (general + COB + a few extra) | `notification-service/sourceData/email_templates_export.csv` |

Ask the owner **which one** to run. Do not run all three: `upload_all_templates.py` already includes the others (existing templates are skipped, so running extra scripts is harmless but pointless).

**Before you start, you need from the owner:** the correct web address of the service in the script, and an access token (a long text starting with something like `Bearer ...`).

### A1. Practice (dry run): only checks the file, sends nothing
```bash
python3 notification-service/upload_templates.py --dry-run
```
(Replace the script name with the one the owner chose.)
1. It prints `Base URL: ...` and asks `Are you sure you want to run the script on this base url? [y/N]`. Type `y`, Enter. (It asks even for a practice run.)
2. Success: it lists the templates it read and says nothing was sent. Failure: it lists the problems in the file. Send them to the owner.

### A2. Real run (only when told "go")
1. The target address is the single line `BASE_URL = "..."` near the top of the script. **Do not change it yourself** unless the owner tells you the exact new value; if the printed address is wrong, answer `N` and tell the owner.
2. Run (put the token the owner gave you in place of `<token>`):
   ```bash
   python3 notification-service/upload_templates.py --header "Authorization: Bearer <token>"
   ```
3. Answer `y` to the question. It prints one line per template:
   - `CREATED`: new template made.
   - `SKIPPED`: it already exists (fine).
   - `FAILED`: a problem. Send the owner the file in the `logs/` folder named `failures_<date>.log`.
4. It is safe to run again: nothing gets duplicated.

---

## B. Pre-prod data loaders

Three small programs. Each reads CSV files from its own `source-of-truth/` folder and adds the rows to one pre-prod database. They only **add** rows that are not already there; they never change or delete existing rows.

| Loader | Folder | Database it fills | Needs these 3 settings in its `.env` |
|---|---|---|---|
| Accounts | `pre-prod/accounts` | accounts DB (`gl_code_config`) | `ACCOUNTS_DB_URL`, `ACCOUNTS_DB_USERNAME`, `ACCOUNTS_DB_PASSWORD` |
| File management | `pre-prod/file-management` | file-management DB (`file_schemas`, `pdf_templates`) | `FILE_MANAGEMENT_DB_URL`, `..._USERNAME`, `..._PASSWORD` |
| Staff user | `pre-prod/staff-user` | entitlements DB (5 `staff_*` tables) | `ENTITLEMENTS_DB_URL`, `..._USERNAME`, `..._PASSWORD` |

Do the steps below **once per loader** (start with the folder of the first loader, then repeat for the others).

### B1. Practice run on your own computer (safe, no real database involved)

This uses a temporary database in Docker, so nothing real is touched. Do this first to see what the loader will do.

1. Make sure Docker Desktop is running.
2. Go to the loader's folder, for example accounts:
   ```bash
   cd /Users/sanskargoel/Documents/vb_repos/scripts/pre-prod/accounts
   ```
3. Start the temporary database:
   ```bash
   docker compose -f local-dev/docker-compose.yml up -d
   ```
4. Point the loader at it and build the program (first time only builds):
   ```bash
   set -a; source local-dev/destination.env; set +a
   JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew clean build
   ```
5. Run the dry run:
   ```bash
   java -jar build/libs/accounts-preprod-0.0.1-SNAPSHOT.jar --dry-run
   ```
   (File names: `file-management-preprod-0.0.1-SNAPSHOT.jar`, `staff-user-preprod-0.0.1-SNAPSHOT.jar` for the other two.)
6. It asks `Are you sure you want to run the script on this database? [y/N]`. The address should say `localhost`. Type `y`.
7. Success: lines saying `N would be inserted` and `Dry-run CSV files are in <folder>`. The folder `dry-run-output/<date-time>/` now holds one CSV per table showing exactly what would be added. Open them (for example in Excel) to check.
8. When finished, remove the temporary database:
   ```bash
   docker compose -f local-dev/docker-compose.yml down -v
   ```

### B2. Dry run against the real pre-prod database

Same as B1 but pointing at the real database. It still writes nothing.

1. Go to the loader's folder. First time only: `cp .env.example .env`, then ask the owner for the real values and fill them in (keep the single quotes around each value).
2. Load the settings, build, and start the menu:
   ```bash
   set -a; source .env; set +a
   JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew clean build
   java -jar build/libs/accounts-preprod-0.0.1-SNAPSHOT.jar
   ```
3. It prints the database address and asks `Are you sure...? [y/N]`. Check with the owner that it is the pre-prod database, then type `y`.
4. A menu appears:
   - `1` Check DB connection: choose this first. You want `OK` on every line.
   - `2` Dry run: writes nothing, shows what would be inserted and saves CSVs in `dry-run-output/`.
   - `3` Actual run.
   - `0` Exit.
5. Choose `1`, then `2`. Send the owner the summary lines and, if they ask, the `dry-run-output/` files.

### B3. Real run (only when told "go")
1. Same start as B2, then choose `3`.
2. It lists the files it will read. Type the full word `yes` and press Enter. Anything else cancels.
3. Success: `N inserted, M already present (skipped)`. It is safe to run again.
4. The `file-management` loader may report **name conflicts** (a name already exists with a different id). It then exits with an error: this is not a crash, send the message to the owner.

---

## C. User migration (old system to new system)

This is the biggest one. It has its own detailed guide: [user-migration/RUNBOOK.md](user-migration/RUNBOOK.md). The short version:

**What you need:** the VPN connected; Java 17; the file `user-migration/.env` filled in by the owner (3 databases: the old MSSQL, and the new entitlements and identity databases); and the input files in `user-migration/source-of-truth/` (`modules`, `module-map`, `roles`, `role-permissions`, `nationality-master`, and optionally `cifs`). Ask the owner to confirm those files are the **final** ones. The `cifs` file is the list of customers to migrate: if it is missing or has no rows, the program migrates **every** customer in the old system, so confirm with the owner which you want.

### C1. Practice run on your own computer (new databases are temporary, the old system is only read)

The old system (MSSQL) is always the real one, but it is only ever **read**. The new databases are temporary ones in Docker.

1. Docker Desktop running.
2. Start the temporary new databases:
   ```bash
   cd /Users/sanskargoel/Documents/vb_repos/scripts/user-migration
   docker compose -f local-dev/docker-compose.yml up -d
   ```
3. Load the settings (the first line loads the real old-system settings, the second points the new databases at your computer):
   ```bash
   set -a; source .env; source local-dev/destination.env; set +a
   ```
4. Start the program:
   ```bash
   JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew --console=plain bootRun
   ```
5. It prints the three databases and asks `Are you sure...? [y/N]`. The two new ones must say `localhost:5433`. Type `y`.
6. Menu: type `1` (check source), then `2` (check destinations). Both must end with `OK`.
7. Type `3` (dry run), then `all`. For each step it shows the files it will read; type `y`. Wait until you see `Dry run finished. Nothing was written to the databases.`
8. The results are in `user-migration/dry-run-output/<date-time>/`, one CSV per table. **They contain real people's personal data.** Share only with the approved reviewer, then delete them:
   ```bash
   rm -rf dry-run-output
   ```
9. Remove the temporary databases when done:
   ```bash
   docker compose -f local-dev/docker-compose.yml down -v
   ```

### C2. Dry run against the real new databases

Same as C1 but **without** the Docker steps (skip 2 and the `local-dev/destination.env` part of 3): load only `.env`, where the owner has put the real destination addresses:
```bash
set -a; source .env; set +a
```
Then follow steps 4 to 8. It still writes nothing to the new databases. (A warning that the old-system login is "more privileged than a real run allows" is fine for a dry run.)

### C3. Real run (only when told "go")

1. Start the program as in C2 and run menu `1` and `2` again; both must be `OK`.
2. Type `4` (Actual run). You see the steps in a list: `NEXT` is the one to do now; later ones are `locked` until the earlier ones are `done`.
3. Type the number of the `NEXT` step, check the files shown and type `y`, then type the full word `yes` when asked. This writes to the new system.
4. Repeat for every step, in order. If a step shows `Stopped:`, do **not** continue: send the full message to the owner.
5. The real run requires a **read-only login** for the old system. If it says "DB logins are over-privileged", ask the owner for one; do not try to bypass it.
6. When all steps say `done`, type `0` twice to exit and tell the owner.

---

## Quick troubleshooting

| What you see | What to do |
|---|---|
| `could not connect: <host name>` | The VPN is off or the address in `.env` is wrong. Connect the VPN and retry; otherwise tell the owner the host name. |
| `FAIL` next to a table | Usually a missing permission or table. Send the full line to the owner. |
| `docker: Cannot connect to the Docker daemon` | Docker Desktop is not running. Open it, wait, retry. |
| `Stopped: ... invalid ...` with a list | A data file has bad rows. Send the list to the owner. |
| `Step N needs source-of-truth/xxx.csv` | That input file is missing. Ask the owner. |
| `port is already allocated` | An old practice database is still running. Run its `docker compose ... down -v` (see the practice steps), then retry. |
| Anything else | Stop. Copy the whole terminal text and send it to the owner. |
