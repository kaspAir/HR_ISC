#!/usr/bin/env bash
# Führt alle Backend- und Frontend-Tests in Containern aus (kein lokales JDK/Node nötig).
# Voraussetzung: Docker. Testcontainers nutzt den Docker-Socket des Hosts.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && (pwd -W 2>/dev/null || pwd))"  # pwd -W liefert unter Git Bash einen Windows-Pfad
export MSYS_NO_PATHCONV=1

echo "== Backend: Unit-, Architektur- und Integrationstests =="
docker run --rm \
  -v "$ROOT:/repo" -v teampulse-m2:/root/.m2 -w /repo/backend \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal \
  -e TESTCONTAINERS_RYUK_DISABLED=true \
  --add-host=host.docker.internal:host-gateway \
  maven:3.9-eclipse-temurin-21 mvn -B verify "$@"

if [ -d "$ROOT/frontend" ] && [ -f "$ROOT/frontend/package.json" ]; then
  echo "== Frontend: Typprüfung und Unit-Tests =="
  docker run --rm -v "$ROOT/frontend:/app" -v teampulse-npm:/root/.npm -w /app node:24-alpine \
    sh -c "npm ci --no-audit --no-fund && npm run typecheck && npm test"
fi
