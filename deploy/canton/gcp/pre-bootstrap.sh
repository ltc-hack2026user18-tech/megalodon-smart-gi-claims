#!/usr/bin/env bash
set -euo pipefail

export CANTON_DATABASE_PASSWORD="$(cat /run/secrets/canton-db-password)"