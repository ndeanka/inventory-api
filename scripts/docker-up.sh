#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

if ! docker ps --format '{{.Names}}' | grep -qx "jsc-redis"; then
  echo "jsc-redis is not running. Start the RedMIS infra: ~/dev/jsc/jsc-redmis/scripts/docker-infra-up.sh" >&2
  exit 1
fi

"${ROOT}/scripts/db-bootstrap.sh"

docker compose -f "${ROOT}/docker-compose.yml" up -d --build
docker compose -f "${ROOT}/docker-compose.yml" ps
