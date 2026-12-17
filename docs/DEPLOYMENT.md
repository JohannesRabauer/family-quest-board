# Deploying to a Raspberry Pi 3

The app runs as two containers: the Quarkus app and Caddy for HTTPS. The database is a file in `./data` on the Pi.

## 1. Prepare the Pi

- Install 64-bit Raspberry Pi OS (arm64) and Docker with the Compose plugin (`curl -fsSL https://get.docker.com | sh`).
- Create the folder layout:

```bash
sudo mkdir -p /opt/family-board/data /opt/family-board/backups
sudo chown -R $USER: /opt/family-board
```

```
/opt/family-board/
  docker-compose.yml
  .env              # Google client id/secret, allowed emails, secrets
  Caddyfile
  data/             # H2 database file
  backups/          # nightly DB copies (last 14)
```

## 2. Make the Pi reachable over HTTPS

Google login and Web Push need a real hostname with HTTPS. Options:

- **Own domain + port forwarding** of 80 and 443 to the Pi. Caddy fetches a Let's Encrypt certificate automatically.
- **Cloudflare Tunnel**: point the tunnel at `http://app:8080` (or at Caddy) and set `FAMILY_DOMAIN` to the tunnel hostname.
- **Tailscale**: works only inside your tailnet; use the `*.ts.net` name with HTTPS enabled.

### Without a domain: tunnel mode

`docker-compose.tunnel.yml` runs only the app, on the Pi's `127.0.0.1:8090`, with no Caddy. From the laptop:

```bash
ssh -N -L 8090:localhost:8090 pi
```

The app is then at http://localhost:8090, and the Google redirect URI is `http://localhost:8090/login/callback` (Google allows plain http for localhost only). Phones can't use it this way, and Web Push needs HTTPS, so this is for trying it out.

## 3. Google OAuth client

1. Google Cloud Console → APIs & Services → OAuth consent screen: set it up (External, testing mode is fine; add the family's Google accounts as test users).
2. Credentials → Create credentials → OAuth client ID → **Web application**.
3. Authorized redirect URI: `https://<FAMILY_DOMAIN>/login/callback`.
4. Put the client ID and secret into `.env`.

## 4. Configure

Copy `.env.example` to `/opt/family-board/.env` and fill it in. At least one email in `FAMILY_USERS` must be a `PARENT`; more members can be added later under Admin. Generate the session secret with `openssl rand -base64 32`.

## 5. Build on Windows, run on the Pi

Building on the Pi is slow, so build the arm64 image on Windows (Docker Desktop with WSL 2):

```powershell
.\scripts\build-arm64.ps1 -PiHost pi@raspberrypi.local
```

The script runs `mvnw.cmd package`, builds `linux/arm64` with `docker buildx`, copies the image plus `docker-compose.yml` and `Caddyfile` to `/opt/family-board`, loads it and starts the stack. Without `-PiHost` it only writes `family-quest-board-arm64.tar`; then copy it yourself and run:

```bash
docker load -i family-quest-board-arm64.tar
docker compose up -d --no-build
```

The first start takes 10–30 seconds on a Pi 3. Check with `docker compose logs -f app` and `docker compose ps` (healthcheck on `/q/health/ready`).

## Memory

The image runs with `-Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1`, and Compose limits the container to 450 MB. Override `JAVA_OPTS` in `.env` if needed.

## Backups and restore

A zip of the database is written to `./backups/family-YYYY-MM-DD.zip` every night at 02:30; the newest 14 are kept. To restore:

```bash
docker compose stop app
unzip -o backups/family-2026-10-22.zip -d data/
docker compose start app
```

## Updating

Every update goes through the deploy script. `-PiHost` is the SSH host or alias of the Pi, `-Target` the folder with the stack:

```powershell
.\scripts\deploy.ps1 -PiHost pi -Target ~/family-quest-board
```

It runs the tests, builds the image, copies it over, stops the app, saves the database to `backups/predeploy/` (last 5 kept), starts the new version and waits for the healthcheck. Flyway migrates the database on start. Instead of passing the parameters every time, set the environment variables `FQB_PI_HOST` and `FQB_PI_TARGET`; without either, the script uses `pi` and `~/family-quest-board`.

## Windows notes

- `.gitattributes` keeps LF endings for `mvnw`, shell scripts, the Dockerfile and Compose files, so they work inside Linux containers.
- Quarkus dev mode runs natively on Windows: `.\mvnw.cmd quarkus:dev`.
