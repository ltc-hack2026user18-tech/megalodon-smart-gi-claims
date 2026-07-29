#!/usr/bin/env bash
set -euo pipefail

readonly CANTON_IMAGE="europe-docker.pkg.dev/da-images/public/docker/canton-base@sha256:34fd5d1f134266bafb41f7449b519c45b5c76b4b2231f1fc508e536c0746c441"
readonly POSTGRES_IMAGE="postgres:16.14-alpine"
readonly RUNTIME_DIR="/var/lib/smartgi-canton/runtime"
readonly DATA_DIR="/var/lib/smartgi-canton/postgres"
readonly SECRET_DIR="/var/lib/smartgi-canton/secrets"
readonly SECRET_FILE="${SECRET_DIR}/canton-db-password"
readonly NETWORK="smartgi-canton"

: "${GCP_PROJECT_ID:?GCP_PROJECT_ID is required}"
: "${CANTON_DATABASE_SECRET:?CANTON_DATABASE_SECRET is required}"

access_token="$({
  curl --fail --silent --show-error \
    --header "Metadata-Flavor: Google" \
    "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token"
} | jq --raw-output '.access_token')"

install --directory --mode 0700 "${SECRET_DIR}"
secret_temp="$(mktemp "${SECRET_DIR}/canton-db-password.XXXXXX")"
trap 'rm -f "${secret_temp}"' EXIT

curl --fail --silent --show-error \
  --header "Authorization: Bearer ${access_token}" \
  "https://secretmanager.googleapis.com/v1/projects/${GCP_PROJECT_ID}/secrets/${CANTON_DATABASE_SECRET}/versions/latest:access" \
  | jq --exit-status --raw-output '.payload.data | @base64d' > "${secret_temp}"
chown root:1001 "${secret_temp}"
chmod 0440 "${secret_temp}"
mv --force "${secret_temp}" "${SECRET_FILE}"
trap - EXIT

install --directory --mode 0750 "${DATA_DIR}"
docker network inspect "${NETWORK}" >/dev/null 2>&1 || docker network create "${NETWORK}" >/dev/null

docker rm --force smartgi-canton smartgi-canton-postgres >/dev/null 2>&1 || true

docker run --detach \
  --name smartgi-canton-postgres \
  --network "${NETWORK}" \
  --network-alias canton-postgres \
  --restart unless-stopped \
  --health-cmd 'pg_isready -U canton -d postgres' \
  --health-interval 5s \
  --health-timeout 3s \
  --health-retries 30 \
  --env POSTGRES_DB=postgres \
  --env POSTGRES_USER=canton \
  --env POSTGRES_PASSWORD_FILE=/run/secrets/canton-db-password \
  --volume "${SECRET_FILE}:/run/secrets/canton-db-password:ro" \
  --volume "${DATA_DIR}:/var/lib/postgresql/data" \
  --volume "${RUNTIME_DIR}/001-create-databases.sh:/docker-entrypoint-initdb.d/001-create-databases.sh:ro" \
  "${POSTGRES_IMAGE}" >/dev/null

for attempt in $(seq 1 60); do
  if [[ "$(docker inspect --format '{{.State.Health.Status}}' smartgi-canton-postgres)" == "healthy" ]]; then
    break
  fi
  if [[ "${attempt}" == "60" ]]; then
    docker logs smartgi-canton-postgres >&2
    exit 1
  fi
  sleep 2
done

docker run --detach \
  --name smartgi-canton \
  --network "${NETWORK}" \
  --restart unless-stopped \
  --health-cmd 'test -f /tmp/smartgi-canton-ready && grpc-health-probe -addr=:5011' \
  --health-interval 5s \
  --health-timeout 3s \
  --health-retries 60 \
  --health-start-period 30s \
  --env CANTON_DATABASE_USERNAME=canton \
  --env LOG_LEVEL_STDOUT=INFO \
  --env LOG_LEVEL_CANTON=INFO \
  --publish 5011:5011 \
  --publish 127.0.0.1:5012:5012 \
  --publish 127.0.0.1:5013:5013 \
  --volume "${SECRET_FILE}:/run/secrets/canton-db-password:ro" \
  --volume "${RUNTIME_DIR}/canton.conf:/app/app.conf:ro" \
  --volume "${RUNTIME_DIR}/bootstrap.sc:/app/bootstrap.sc:ro" \
  --volume "${RUNTIME_DIR}/pre-bootstrap.sh:/app/pre-bootstrap.sh:ro" \
  "${CANTON_IMAGE}" >/dev/null

for attempt in $(seq 1 90); do
  if [[ "$(docker inspect --format '{{.State.Health.Status}}' smartgi-canton)" == "healthy" ]]; then
    exit 0
  fi
  if [[ "${attempt}" == "90" ]]; then
    docker logs smartgi-canton >&2
    exit 1
  fi
  sleep 2
done