# Agent notes

Family Quest Board: Quarkus + Qute app, see [README.md](README.md) and [SPEC.md](SPEC.md).

## Deployment: the family's Raspberry Pi

The app runs on a local Raspberry Pi, reachable over SSH. The deploy script takes the SSH host from `-PiHost` or the environment variable `FQB_PI_HOST` (default: the alias `pi`) and the stack's folder from `-Target` or `FQB_PI_TARGET` (default: `~/family-quest-board`). The Compose stack lives in that folder on the Pi (app + Caddy; `.env` with the secrets is only there, never in the repo).

**Every deployment goes through the deploy script**, run from the repo root on Windows:

```powershell
.\scripts\deploy.ps1
```

It runs the tests, builds the `linux/arm64` image with Docker Desktop, copies it plus `docker-compose.yml` and `Caddyfile` to the Pi, stops the app, saves a copy of the database to `backups/predeploy/` (last 5 kept), starts the new version and waits until the container is healthy. `-SkipTests` skips the test run. Do not deploy by hand with `docker` or `scp` commands; fix the script instead if something is missing.

When the user asks to "deploy" or to put changes "on the Pi", run this script after the changes are committed and the tests pass, then report the result (healthy or the log tail).

## Git

No pull requests. Commit finished work and push it straight to `main` without asking first.

## Working on the code

- Local dev: `.\mvnw.cmd quarkus:dev` (fake login at `/dev/login`), tests: `.\mvnw.cmd test` (~3 min, includes the Playwright browser tests in `src/test/java/.../e2e`).
- New features get a browser test in `e2e` alongside API tests. Base class `BrowserTest`: `open(email)` logs in via the dev header, pages fail on any JavaScript error, confirmation dialogs are accepted (`dismissNextDialog` for "Cancel"), `FORCE` clicks buttons with endless animations, `drag` moves cards. Test data is shared across classes, so use unique titles (`UUID`) and relative point balances.
- Database changes: add a new Flyway file `src/main/resources/db/migration/V<n>__<name>.sql`; never edit an existing one (the Pi's database has already run them).
- Reference own CSS/JS in templates as `/css/app.css?v={assetVersion}`: Quarkus caches static files for a day, and the version makes browsers load new ones after a deploy.
- UI rules (from the ui-ux-pro-max skill review): every drag action also has a button; buttons are at least 44px high with 8px gaps and carry a text label (emoji alone is not a label); white text only on `--action`/`--action-2`/`--ok-strong` (≥ 4.5:1 contrast), never on `--done`, `--pink` or `--primary`; keyboard focus stays visible; animations respect `prefers-reduced-motion`.
- All UI text goes into both `src/main/resources/messages/msg_de.properties` and `msg_en.properties`; German is the default.
