#!/usr/bin/env bash
# Erzeugt eine lokale .env mit zufälligen Passwörtern (wird nicht eingecheckt).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ENV="$ROOT/.env"
if [ -f "$ENV" ]; then echo ".env existiert bereits – nichts geändert."; exit 0; fi
gen() { LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 24; }
cat > "$ENV" <<EOT
TP_HTTP_PORT=8480
TP_PUBLIC_URL=http://localhost:8480
POSTGRES_PASSWORD=$(gen)
TP_DB_OWNER_PASSWORD=$(gen)
TP_DB_APP_PASSWORD=$(gen)
KC_DB_PASSWORD=$(gen)
KC_ADMIN_PASSWORD=$(gen)
TP_DEV_USER_PASSWORD=$(gen)
EOT
echo ".env erzeugt. Passwort der Entwicklungsbenutzer: $(grep TP_DEV_USER_PASSWORD "$ENV" | cut -d= -f2)"
