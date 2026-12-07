# UprisingCore administration update status

This update adds a first integrated administration layer on top of the gameplay ZIP.

## Implemented in this update
- Expanded `/ucadmin` console with clickable entries for reports, online staff/player listing, staff applications, warnings, staff notes, maintenance, broadcasts, analytics, backups, chat filter, audit log, and gameplay-system command shortcuts.
- Persistent warning records (`/warn <player> <reason>`, `/warn <player> list`).
- Persistent internal staff notes (`/staffnote <player> <note>`, `/staffnote <player> list`).
- Staff applications (`/staffapply <message>`) and pending-application review in the admin GUI.
- Server announcements (`/broadcast <message>`).
- Maintenance mode (`/maintenance [on|off]`) with login rejection and bypass permission.
- Persistent administrative audit log (`/audit`).
- Configurable chat filter enabled flag and blocked-word list in `administration.yml`; bypass permission is available.
- Manual GUI backup plus daily asynchronous ZIP backups of the UprisingCore plugin data folder (first scheduled run after five minutes).
- Server analytics panel showing online count, max players, and one-minute TPS.
- Duplicate `uprisingcore.admin` permission declaration removed from `plugin.yml`.

## Commands and permissions
- `/ucadmin` — `uprisingcore.admin`
- `/broadcast <message>` — `uprisingcore.broadcast`
- `/maintenance [on|off]` — `uprisingcore.maintenance`
- `/warn <player> <reason|list>` — `uprisingcore.warn`
- `/staffnote <player> <note|list>` — `uprisingcore.staff.notes`
- `/audit` — `uprisingcore.audit`
- `/staffapply <message>` — `uprisingcore.staffapply`
- Maintenance bypass — `uprisingcore.maintenance.bypass`
- Chat filter bypass — `uprisingcore.chatfilter.bypass`
- Application review — `uprisingcore.applications`

## Not yet implemented / not claimed complete
- Automated world/server-wide backups (the current backup job snapshots the UprisingCore plugin data folder only).
- Alt-account detection alerts.
- A dedicated full-screen staff-management GUI for all staff actions.
- Staff application approve/reject workflow.
- In-game chat-filter word editor (blocked words can currently be configured in `plugins/UprisingCore/administration.yml`).
- Deep analytics dashboards and scheduled reports.
- Full end-to-end Paper server testing.

## Verification
- `plugin.yml` was parsed with duplicate-key detection: passed.
- ZIP archive integrity: checked when packaging.
- Maven compilation and live Paper testing: not run; Maven is unavailable in this environment.
