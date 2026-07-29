#!/usr/bin/env bash
set -euo pipefail

export DEBIAN_FRONTEND=noninteractive

apt-get update
apt-get install --yes --no-install-recommends ca-certificates curl docker.io jq
systemctl enable --now docker.service

install --directory --mode 0750 /var/lib/smartgi-canton/runtime
install --directory --mode 0700 /var/lib/smartgi-canton/secrets

docker pull postgres:16.14-alpine
docker pull europe-docker.pkg.dev/da-images/public/docker/canton-base@sha256:34fd5d1f134266bafb41f7449b519c45b5c76b4b2231f1fc508e536c0746c441