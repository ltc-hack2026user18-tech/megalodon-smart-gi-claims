#!/bin/sh
set -eu

for database_name in canton_sequencer canton_mediator canton_participant; do
    psql --set=ON_ERROR_STOP=1 \
        --username "$POSTGRES_USER" \
        --dbname "$POSTGRES_DB" \
        --set=database_name="$database_name" \
        --set=owner_name="$POSTGRES_USER" <<'SQL'
CREATE DATABASE :"database_name" OWNER :"owner_name" ENCODING 'UTF8';
SQL

    psql --set=ON_ERROR_STOP=1 \
        --username "$POSTGRES_USER" \
        --dbname "$database_name" \
        --set=owner_name="$POSTGRES_USER" <<'SQL'
ALTER SCHEMA public OWNER TO :"owner_name";
SQL
done