# User migration: step-by-step guide (no background needed)

## What this does

It copies user data from the **old system** into the **new system**. It never changes or deletes anything in the old
system: it only reads from it. In the new system it only adds or updates rows.

It has two modes:

- **Dry run** (practice): reads everything, writes **nothing** to the new system, and saves the rows it *would*
  write into spreadsheet files (CSV) for someone to check.
- **Actual run** (for real): really writes into the new system. Only do this when the owner of the migration
  has told you to.

> **Rule:** always do a dry run first. Never do the actual run unless you have been told "go".

---

## Before you start (checklist)

Tick every box. If one is missing, stop and ask the migration owner.

- [ ] You are on the company VPN / network that can reach the databases.
- [ ] Java 17 is installed. Check: open a terminal and run `java -version`. It should say 17.
- [ ] You have the file `.env` in the `user-migration` folder, filled in by the owner (database addresses, usernames,
      passwords). **Never share it, never paste it in chat or email, never commit it.**
- [ ] The folder `source-of-truth/` contains these files (names matter):

  | File | Used by step |
  |---|---|
  | `modules.csv` (or `modules-template.csv`) | 1 |
  | `module-map.csv` | 2, 5 and 6 |
  | `roles.csv` and `role-permissions.csv` (or the `-template` versions) | 3 |
  | `cifs.csv` (or `cifs-template.csv`), **optional** | 4, 5 and 6 |
  | `nationality-master.csv` | 5 |

  Ask the owner to confirm these are the **final** files, not examples. The `cifs` file in particular must list
  the real customers (CIFs) to migrate.

---

## Part 1: Start the program

1. Open the **Terminal** app.
2. Go to the project folder:
   ```bash
   cd /Users/sanskargoel/Documents/vb_repos/scripts/user-migration
   ```
3. Load the connection settings (run this exactly, in the same terminal window you will use next):
   ```bash
   set -a; source .env; set +a
   ```
4. Start the program:
   ```bash
   JAVA_HOME=/Users/sanskargoel/Library/Java/JavaVirtualMachines/ms-17.0.17/Contents/Home ./gradlew --console=plain bootRun
   ```
   Wait until you see a question starting with **"Are you sure you want to run..."**.
5. It prints the three databases it will use (passwords are hidden). Check with the owner that these are the right
   ones, then type `y` and press Enter. Anything else cancels.

You will now see this menu. You can always come back to it.

```
 1) Check DB connection: source (legacy MSSQL)
 2) Check DB connection: destination (entitlements + identity)
 3) Dry run (writes nothing, exports the rows as CSV files for review)
 4) Actual run (writes to the destination databases)
 0) Exit
```

Type the number and press Enter.

---

## Part 2: Check the connections

1. Type `1`, Enter. Wait. You want to see `=> source OK` and green-style `ok` lines.
2. Type `2`, Enter. You want `=> entitlements OK` and `=> identity OK`.

If you see `FAIL`, **stop** and go to *"If something goes wrong"* at the bottom. A `warn` line is only a warning.

---

## Part 3: Dry run (practice)

1. Type `3`, Enter.
2. It lists the steps. Type `all` and press Enter (or just press Enter).
3. For each step it shows the files it will read and asks `Use these files? [Y/n]`.
   Check the file names look right and type `y`.
4. It checks the connections again, then runs the steps one after another. This can take a while. Do not close the
   terminal.
5. Success looks like: `Dry run finished. Nothing was written to the databases.`
   Failure looks like: a line starting with `Stopped:` that explains the problem. Copy that whole message and send it to the
   owner. Do not try to fix data yourself.
6. The results are saved in `dry-run-output/<date-time>/`, one CSV file per table. Send that folder to the owner (or whoever
   checks the data) through the approved way. **These files contain real people's personal data: do not email
   them casually, do not upload them anywhere public.**
7. When the owner has finished checking, **delete the folder**:
   ```bash
   rm -rf dry-run-output
   ```

> A warning that the source login is "more privileged than a real run allows" is fine for a dry run, but the actual
> run will refuse to start until the owner provides a read-only login for the old system.

---

## Part 4: Actual run (only when told "go")

1. From the menu type `4`, Enter. You see a list of steps, each with a status:
   - `NEXT`: the one you must do now
   - `locked`: cannot be done yet, you must finish the earlier steps first
   - `done`: finished
   - `not built yet`: ignore it (no step is in this state now)
2. Type the number of the step marked `NEXT` and press Enter.
3. It shows the files it will read. Check and type `y`.
4. It asks you to type `yes` (the full word). This is the point of no return for that step: it writes into the new
   system. Type `yes` only if you were told to run this step.
5. Wait for it to finish. When it succeeds you are back at the list and that step says `done`; the next one says `NEXT`.
6. Repeat for each step, **in order**. You cannot skip ahead.
7. If a step shows `Stopped:`, **do not run anything else**. Send the full message to the owner. After it is fixed you
   choose the same step again (it is safe to repeat; nothing gets duplicated).
8. When every step says `done` (except "not built yet"), type `0` to go back, then `0` to exit. Tell the owner you have finished.

If you close the terminal part-way, the list forgets what is done and starts from step 1 again. That is safe (repeats
update the same rows), but tell the owner exactly which step you had reached.

---

## What the steps are (for your information only)

1. Modules: loads the list of app modules.
2. Bank limits: loads bank-wide limits.
3. Default roles and permissions.
4. A standard role for every customer (CIF).
5. Users, their roles, permissions and limits.
6. Authority matrix: the approval chains per amount band.

---

## If something goes wrong

| What you see | What to do |
|---|---|
| `could not connect: <some host name>` | Your VPN is probably off, or the address in `.env` is wrong. Connect the VPN and try again; if it persists, tell the owner the host name shown. |
| `FAIL` next to a table | Tell the owner the full line. It usually means a missing permission. |
| `Step N needs source-of-truth/xxx.csv` | That file is missing from the folder. Ask the owner for it. |
| `Stopped: ... invalid ...` with a list of rows | The input file has bad data. Send the list to the owner. |
| `Refusing to run, DB logins are over-privileged` | The actual run needs a read-only login for the old system. Ask the owner. |
| `Locked` step | Finish the step marked `NEXT` first. |
| Anything you do not understand | Stop. Copy the full text of the terminal and send it to the owner. |

## Golden rules

- Dry run first, always. Actual run only on instruction.
- Never edit the database yourself, never open the database tools to "fix" something.
- Never share `.env`, passwords, or the dry-run CSV files outside the approved people.
- When in doubt, stop and ask. Stopping is always safe; nothing is half-written in a way that cannot be repeated.
