#!/usr/bin/env bash
# End-to-End-Tests (Playwright im Container) gegen die laufende lokale Umgebung; erzeugt Screenshots.
# Voraussetzung: docker compose up -d --build
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && (pwd -W 2>/dev/null || pwd))"  # pwd -W liefert unter Git Bash einen Windows-Pfad
export MSYS_NO_PATHCONV=1
set -a; . "$ROOT/.env"; set +a
WEB="$(cd "$(dirname "$0")/.." && docker compose ps -q web)"
mkdir -p "$ROOT/docs/screenshots"
docker run --rm --network "container:$WEB" \
  -v "$ROOT/tools/e2e:/e2e" -v "$ROOT/docs/screenshots:/out" -v teampulse-npm:/root/.npm -w /e2e \
  -e TP_DEV_USER_PASSWORD="$TP_DEV_USER_PASSWORD" -e TP_SCREENSHOT_DIR=/out \
  -e TP_E2E_BASE_URL="http://localhost:${TP_HTTP_PORT:-8480}" \
  mcr.microsoft.com/playwright:v1.66.0-noble sh -c "npm install --no-audit --no-fund >/dev/null && npx playwright test"
