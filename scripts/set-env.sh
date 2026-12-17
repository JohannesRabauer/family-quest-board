#!/usr/bin/env bash
# Sets values in .env without an editor: asks for each named variable (input hidden, so pasting a
# secret doesn't show it), then replaces its line or appends it.
#
# Usage, from the laptop (pi = SSH host or alias of the Pi):
#   ssh -t pi family-quest-board/set-env.sh GOOGLE_CLIENT_ID GOOGLE_CLIENT_SECRET
# Afterwards recreate the app so it reads them:
#   ssh pi 'cd family-quest-board && docker compose up -d --force-recreate app'
set -euo pipefail

env_file="$(dirname "$0")/.env"
[ -f "$env_file" ] || (umask 077; : > "$env_file")
[ $# -gt 0 ] || { echo "usage: $0 VAR [VAR...]" >&2; exit 1; }

for var in "$@"; do
    [[ "$var" =~ ^[A-Z0-9_]+$ ]] || { echo "invalid variable name: $var" >&2; exit 1; }
    read -r -s -p "$var (input hidden): " value
    echo
    value="${value//$'\r'/}"
    [ -n "$value" ] || { echo "empty, $var left unchanged"; continue; }
    tmp="$(mktemp "$env_file.XXXXXX")"
    # Rewrite with awk instead of sed so values with |, & or / need no escaping.
    VAR="$var" VALUE="$value" awk '
        BEGIN { done = 0 }
        index($0, ENVIRON["VAR"] "=") == 1 { print ENVIRON["VAR"] "=" ENVIRON["VALUE"]; done = 1; next }
        { print }
        END { if (!done) print ENVIRON["VAR"] "=" ENVIRON["VALUE"] }
    ' "$env_file" > "$tmp"
    chmod 600 "$tmp"
    mv "$tmp" "$env_file"
    echo "$var set (${#value} characters)"
done
