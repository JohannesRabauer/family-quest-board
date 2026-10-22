# Family Quest Board – Spec

Oct 22, 2026 · @Johannes R

## Overview & goals

A small, self-hosted family app: every family member gets a fresh Kanban board each day, parents assign tasks, kids earn reward points and spend them on treats like screen time or parent time. It runs on a Raspberry Pi 3 in Docker Compose, built with Quarkus and server-rendered templates.

- **Daily boards:** each day is a new board per person with columns To do, Doing, Done.
- **Tasks from anyone to anyone:** one-off tasks ("Math homework"), dated tasks ("Dentist on Friday") and recurring tasks ("Clean your room, daily at 18:00").
- **Gamification:** points per completed task, a reward shop, optional chores kids can pick themselves.
- **Lightweight:** like a tiny Trello for a family of a few users, not a project tool. Fun, colourful, works well on a phone.
- **Non-goals:** multi-family hosting, complex workflows, sprints, attachments (for v1).

## Roles & permissions

Two roles: PARENT (admin) and CHILD (user). Login is Google only; only emails on an allow-list can enter, and each email is mapped to a role.

| Action | Parent | Child |
| --- | --- | --- |
| See own daily board | Yes | Yes |
| See everyone's boards | Yes | Yes (read-only for others) |
| Create a task for anyone | Yes | Yes |
| Set reward points on a task | Any value | No; uses a default (e.g. 5) or a value from the chore catalog |
| Create recurring tasks | Yes | No |
| Move own tasks across columns | Yes | Yes |
| Approve a "Done" task (releases points) | Yes | No |
| Comment on tasks | Yes | Yes |
| Pick an optional chore from the catalog | Yes | Yes |
| Manage chore catalog and reward shop | Yes | No |
| Redeem points in the shop | n/a | Yes (parent confirms) |
| Adjust points manually (bonus/penalty) | Yes | No |
| Manage users and allow-list | Yes | No |

Points are only credited when a parent approves the completed task, so kids can't farm points by dragging cards to Done.

## Features

### Daily board

- Default view after login: "My day" for today, with To do / Doing / Done columns and drag-and-drop (SortableJS, no heavy frontend framework).
- Date picker and previous/next day arrows; a "Family" view shows everyone's board side by side.
- Unfinished one-off tasks roll over to the next day (marked as overdue); recurring task instances do not roll over.
- Header shows the user's avatar, current points balance and a streak counter.

### Tasks

- Fields: title, description, assignee, creator, date (or none = "backlog"), due time (optional), points, status, category emoji.
- Types: one-off for today, dated (appears on that date's board), recurring.
- Recurring rules: daily, specific weekdays (e.g. Mon–Fri), weekly, monthly on a day; with an optional time like 18:00. A nightly job (and on-demand when a board is opened) generates the day's instances from the templates.
- Comments: simple thread per task, with author and timestamp.

### Notifications

- At a task's time (e.g. 18:00 "Clean your room"), the assignee gets a push notification; plus an optional morning summary ("You have 4 tasks today").
- v1: Web Push from a PWA (service worker + VAPID keys). Needs HTTPS. Fallback: in-app toast and badge when the page is open.
- Alternative if Web Push is a hassle: self-hosted or public ntfy topics per child.

### Rewards

- Each completed and approved task credits its points (default 5).
- **Chore catalog:** parents define optional chores with fixed points (Walk the dog 10, Help cook 15). Kids pick one and it lands on their board.
- **Reward shop:** parents define rewards with a cost (30 min TV 20, 30 min video games 25, Parent time: board game 15). A kid redeems, a parent confirms, points are deducted.
- **Ledger:** every point change is a row (earned, redeemed, bonus, penalty) so balances are auditable.
- Fun extras (later): badges for streaks, confetti animation on Done, weekly family leaderboard.

### Look & feel

- Bright, playful palette, big touch targets, rounded cards, emoji per category, mobile-first.
- Light and dark mode; installable as a PWA on phones and tablets.

### Language

- German is the default UI language; English is available as a switch.
- Each user can toggle DE/EN in the header; the choice is saved on their profile (AppUser.locale) and survives logins.
- All UI text lives in message bundles (no hard-coded strings in templates). Dates and times use the user's locale (e.g. "Donnerstag, 22. Oktober" vs "Thursday, October 22").
- User-entered content (task titles, comments, rewards) is not translated.
- Push notifications are sent in the recipient's language.

## Tech stack & architecture

One Quarkus container plus a reverse proxy, with the database as a file on the Pi's disk mounted into the container. No separate database container.

| Concern | Choice | Why |
| --- | --- | --- |
| Runtime | Java 21, Quarkus (JVM mode) | Native builds for ARM are slow and fiddly; JVM mode with a small heap fits a Pi 3 |
| Templates | Qute (Quarkus native) | Quarkus has no first-class Thymeleaf support; Qute has nearly the same syntax and is type-safe; its type-safe message bundles handle German (default) and English. Thymeleaf is possible manually if you insist |
| Interactivity | htmx + SortableJS + a little vanilla JS | Server-rendered, tiny payloads, no build pipeline |
| Styling | Hand-written CSS or Pico.css + custom theme | Lightweight, fun, mobile-first |
| Persistence | Hibernate ORM with Panache, H2 in file mode (or SQLite) | Single file in a mounted volume, e.g. ./data/family.mv.db |
| Migrations | Flyway | Schema versioned from day one |
| Auth | quarkus-oidc, Google as provider, web-app flow | Login with Google; allow-list of emails mapped to roles |
| Jobs | quarkus-scheduler | Generate recurring instances, send due notifications, nightly backup |
| Push | Web Push (VAPID) via a Java web-push library | Phone notifications from the PWA |
| Proxy / HTTPS | Caddy container | Automatic HTTPS; required for Google OAuth redirects and Web Push |

**Raspberry Pi 3 constraints:** 1 GB RAM and a slow CPU. Use a 64-bit Raspberry Pi OS (arm64), run with about -Xmx256m and -XX:+UseSerialGC, and expect 10–30 s startup. Build images on the Windows machine for linux/arm64 rather than on the Pi.

**Request flow:** phone browser → Caddy (HTTPS) → Quarkus (Qute pages + htmx endpoints) → H2 file on the host volume. The scheduler inside Quarkus fires push messages to the browsers' push services.

## Data model

Eight tables cover v1. Balances are derived from the ledger, never stored directly.

| Entity | Key fields |
| --- | --- |
| AppUser | id, email, displayName, avatarUrl, role (PARENT/CHILD), color, locale (de/en, default de), active |
| TaskTemplate | id, title, description, assigneeId, creatorId, points, rule (DAILY/WEEKDAYS/WEEKLY/MONTHLY), daysMask, dayOfMonth, timeOfDay, startDate, endDate, emoji |
| Task | id, templateId (nullable), title, description, assigneeId, creatorId, date (nullable = backlog), timeOfDay, points, status (TODO/DOING/DONE/APPROVED), sortOrder, completedAt, approvedById |
| Comment | id, taskId, authorId, text, createdAt |
| Chore | id, title, emoji, points, active (the pick-yourself catalog) |
| Reward | id, title, emoji, cost, active (the shop) |
| PointEntry | id, userId, delta, reason (TASK/REDEEM/BONUS/PENALTY), taskId, rewardId, createdById, createdAt, confirmed |
| PushSubscription | id, userId, endpoint, p256dh, auth, createdAt |

Unique constraint on (templateId, date) in Task, so generating recurring instances twice is harmless.

## Deployment & Windows dev notes

Develop on Windows with Quarkus dev mode, build an arm64 image there, and run it on the Pi with Docker Compose.

**Host layout on the Pi**

```
/opt/family-board/
  docker-compose.yml
  .env              # Google client id/secret, VAPID keys, allowed emails
  Caddyfile
  data/             # H2 database file (mounted into the app container)
  backups/          # nightly DB copies
```

**Compose services:** app (Quarkus image, volume ./data:/data, JAVA\_OPTS with -Xmx256m, restart unless-stopped, healthcheck on /q/health) and caddy (ports 80/443, volume for certificates).

**Windows specifics**

- Use mvnw.cmd (or PowerShell) for Maven; Quarkus dev mode works natively: ./mvnw.cmd quarkus:dev.
- Docker Desktop with WSL 2; build for the Pi with docker buildx build --platform linux/arm64, then push to a registry or docker save / scp the image.
- Add a .gitattributes with "\*.sh text eol=lf" and "mvnw text eol=lf", otherwise CRLF line endings break scripts inside Linux containers.
- Watch path separators in any scripts; prefer relative paths in compose files.

**Google login setup:** create an OAuth client in Google Cloud Console (type Web application). Google only accepts redirect URIs on a real domain with HTTPS, or localhost, so the Pi needs a reachable hostname (see open questions).

**Backups:** the scheduler copies the DB file to ./backups nightly and keeps the last 14 copies.

## Implementation plan for Claude Code

Export this doc as Markdown, save it as SPEC.md in the repo root, and tell Claude Code: "Read SPEC.md and implement milestone 1. The dev machine is Windows." Then go milestone by milestone.

1. **Skeleton:** Quarkus project (Maven), Qute, Panache, H2 file DB, Flyway, health endpoint, i18n setup (German default, English), Dockerfile (arm64-friendly JVM base image), docker-compose.yml with ./data volume.
2. **Auth:** Google OIDC login, email allow-list from config, role mapping, dev-mode fake login for local testing.
3. **Daily board:** task CRUD, columns, drag-and-drop with htmx + SortableJS, day navigation, family view.
4. **Recurring tasks:** templates, instance generation job, rollover of unfinished one-off tasks.
5. **Comments.**
6. **Rewards:** approval flow, ledger, chore catalog, reward shop, redemption confirmation.
7. **Notifications:** PWA manifest, service worker, Web Push subscription, scheduled due-time and morning pushes.
8. **Polish & deploy:** theme, confetti, Caddy HTTPS, backups, arm64 build and deploy guide.

## Open questions

- [ ] How will the Pi be reachable over HTTPS for Google login and push: own domain with port forwarding, Cloudflare Tunnel, or Tailscale (only inside your tailnet)?
- [ ] H2 or SQLite for the database file? (Spec assumes H2 because Quarkus supports it out of the box.)
- [ ] Are Qute templates fine instead of Thymeleaf?
- [ ] Kids' phones: Android or iPhone? iPhones only get Web Push when the app is added to the home screen.
- [ ] Default points per task, and the starting reward shop prices.
- [ ] Do points expire or can they be saved indefinitely?
- [ ] Should kids see each other's boards and point balances?
