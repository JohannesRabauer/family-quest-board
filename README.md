# Family Quest Board 🏆

A small, self-hosted family app: every family member gets a fresh Kanban board each day, parents assign tasks, kids earn reward points and spend them on treats like screen time or parent time. It runs on a Raspberry Pi 3 in Docker Compose, built with Quarkus and server-rendered Qute templates.

The full specification is in [SPEC.md](SPEC.md).

## Features

- **Daily boards** per person with To do / Doing / Done, drag and drop (SortableJS) plus a ➜ button for phones, day navigation and a family view.
- **Tasks**: parents create them for anyone; kids create tasks only for themselves and without points (a parent can add points). Kids work only on their own tasks: move them, run the timer, comment and add photos; editing and deleting is for parents. One-off, dated, or backlog ("someday"); emoji, time, notes, comments.
- **History** of every task (created, edited fields, moves, timer, comments, photos, approvals: who and when) in a dialog on the task page.
- **Task length and timer**: an optional length (10/15/30 minutes or any other). The timer is its own control on the task page: start, pause, and reset (asks first, then stays stopped). It is independent of the task's column: starting or finishing a task does not touch it, and running out does not finish the task. When time is up: a gentle 10-second chime (also in a background tab) and a push notification.
- **Photos** on tasks: add them on the task page or in the "new task" form (phones shrink them before uploading), see them in a gallery with a full-screen viewer (swipe, arrow keys), as a cover on the board card and next to finished tasks on the approvals page. Stored in `data/uploads`, copied to `backups/uploads` nightly.
- **Recurring tasks** (parents): daily, chosen weekdays, weekly, monthly, with an optional time. Editable as a series; days not started yet follow the change. Instances are generated nightly, on startup and when a board is opened. Unfinished one-off tasks roll over to today and are marked overdue.
- **Duties and extras**: a parent's task is a duty ("Pflichtaufgabe") unless unticked. Extras from the catalog unlock only when all of the day's duties are approved, and only one extra at a time (the next after the previous one is approved). Extras can require asking first (a parent says yes under "Freigaben") and carry a "so sieht fertig aus" description and example photo.
- **"Wie vorher"**: the new-task form offers recent tasks to start from.
- **Rewards**: points are credited only when a parent approves a finished task, and they are valid only on that day (every morning starts at 0). Kids pick extra chores from a catalog and redeem points in the reward shop; a parent confirms each redemption. Every change is a ledger row, so balances are auditable. Parents can give bonuses and penalties.
- **Streaks** (days in a row with everything done) and confetti.
- **Notifications**: Web Push at a task's time and an optional morning summary; in-page toasts and an app badge while the app is open.
- **Login with Google** only, restricted to an allow-list of emails mapped to the roles PARENT and CHILD.
- **German by default, English** switchable per user in the header. All UI text lives in `src/main/resources/messages/`.
- PWA (installable), light and dark mode, mobile first.

## Tech stack

Java 21, Quarkus 3.40 (JVM mode), Qute, Quarkus REST, Hibernate ORM with Panache, H2 (file), Flyway, quarkus-oidc (Google), quarkus-scheduler, htmx + SortableJS + vanilla JS, hand-written CSS. Web Push (VAPID, RFC 8291) is implemented with JDK crypto only. Caddy terminates HTTPS.

## Run it locally (Windows)

Requirements: JDK 21 or newer.

```powershell
.\mvnw.cmd quarkus:dev
```

Open http://localhost:8080. In dev mode Google is replaced by a fake login at `/dev/login` with a demo family (Mama, Papa, Lena, Max) and demo tasks. The database lives in `./data`. If port 8080 is taken, add `-Dquarkus.http.port=8085`.

Tests (about 3 minutes; the first run downloads a headless Chromium):

```powershell
.\mvnw.cmd test
```

Besides API and service tests, `src/test/java/.../e2e` drives the whole app in a real browser with Playwright: every page for kids and parents (desktop, and phone in dark mode), creating/editing/deleting tasks, the timer with its alarm and restart, the ➜ button and drag and drop, backlog, recurring tasks, comments, the chore catalog, shop and points, and adding family members.

## Configuration

Everything is set through environment variables; see [.env.example](.env.example).

| Variable | Purpose |
| --- | --- |
| `FAMILY_DOMAIN` | Public hostname; Caddy gets the HTTPS certificate for it |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Google OAuth client (web application) |
| `FAMILY_USERS` | Allow-list seeded on start: `email:ROLE:Name,...` |
| `SESSION_SECRET` | 32+ characters, encrypts the login cookie |
| `VAPID_SUBJECT` | Contact for push services; keys are generated automatically |
| `FAMILY_ZONE` | Time zone that defines "today" (default `Europe/Berlin`) |
| `FAMILY_DEFAULT_POINTS` | Points a parent's new task starts with (default 5); kids' own tasks start at 0 |
| `FAMILY_MORNING_CRON` | When the morning summary is sent (default 07:00) |

## Deploy to the Raspberry Pi

See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md). Short version, with `pi` being the SSH host or alias of your Pi:

```powershell
.\scripts\deploy.ps1 -PiHost pi -Target ~/family-quest-board
```

## Decisions on the spec's open questions

- **Database:** H2 in file mode (`./data/family.mv.db`), backed up nightly to `./backups` (last 14 kept).
- **Templates:** Qute, as Quarkus supports it natively.
- **Points:** do not expire. Kids can see each other's boards (read-only) and balances on the family page.
- **Default points:** 5; starter chores and rewards from the spec are seeded and editable under Admin.
- **Reachability:** any option that gives the Pi a real HTTPS hostname works (own domain + port forwarding, Cloudflare Tunnel, or Tailscale with `tailscale cert`). iPhones only get Web Push after "Add to Home Screen".
