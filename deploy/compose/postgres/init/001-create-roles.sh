#!/bin/sh
set -eu

: "${SMARTGI_MIGRATOR_PASSWORD:?SMARTGI_MIGRATOR_PASSWORD is required}"
: "${SMARTGI_APP_PASSWORD:?SMARTGI_APP_PASSWORD is required}"

psql --set=ON_ERROR_STOP=1 \
    --username "$POSTGRES_USER" \
    --dbname "$POSTGRES_DB" \
    --set=database_name="$POSTGRES_DB" \
    --set=migrator_password="$SMARTGI_MIGRATOR_PASSWORD" \
    --set=app_password="$SMARTGI_APP_PASSWORD" <<'SQL'
CREATE ROLE smartgi_migrator LOGIN PASSWORD :'migrator_password';
CREATE ROLE smartgi_app LOGIN PASSWORD :'app_password';

GRANT CONNECT ON DATABASE :"database_name" TO smartgi_migrator, smartgi_app;
GRANT USAGE, CREATE ON SCHEMA public TO smartgi_migrator;
GRANT USAGE ON SCHEMA public TO smartgi_app;

ALTER DEFAULT PRIVILEGES FOR ROLE smartgi_migrator IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO smartgi_app;
ALTER DEFAULT PRIVILEGES FOR ROLE smartgi_migrator IN SCHEMA public
    GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO smartgi_app;
SQL