#!/bin/sh
# Laufzeitkonfiguration des Frontends aus Umgebungsvariablen (IdP ohne Neubuild austauschbar, IAM-07).
set -eu
: "${TP_OIDC_AUTHORITY:?TP_OIDC_AUTHORITY fehlt}"
: "${TP_OIDC_CLIENT_ID:=teampulse-admin}"
cat > /usr/share/nginx/html/config.json <<JSON
{ "authority": "${TP_OIDC_AUTHORITY}", "clientId": "${TP_OIDC_CLIENT_ID}" }
JSON
