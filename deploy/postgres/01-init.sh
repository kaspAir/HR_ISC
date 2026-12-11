#!/bin/sh
# Legt Datenbanken und Rollen an (einmalig beim ersten Start des Volumes).
# tp_owner: Eigentümer/Migrationen · tp_app: Laufzeit (nur DML) · keycloak: IdP-Datenbank.
set -eu
: "${TP_DB_OWNER_PASSWORD:?}" "${TP_DB_APP_PASSWORD:?}" "${KC_DB_PASSWORD:?}"
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
  -v owner_pw="$TP_DB_OWNER_PASSWORD" -v app_pw="$TP_DB_APP_PASSWORD" -v kc_pw="$KC_DB_PASSWORD" <<'SQL'
create role tp_owner login password :'owner_pw';
create role tp_app login password :'app_pw';
create role keycloak login password :'kc_pw';
create database teampulse owner tp_owner;
create database keycloak owner keycloak;
revoke all on database teampulse from public;
grant connect on database teampulse to tp_app;
SQL
