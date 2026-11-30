#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
POSTGRES_CONTAINER="jsc-postgres"
DATABASE="inventory"
OWNER_ROLE="inventory"

psql_admin() {
  docker exec -i "${POSTGRES_CONTAINER}" psql -U postgres -v ON_ERROR_STOP=1 "$@"
}

if ! docker ps --format '{{.Names}}' | grep -qx "${POSTGRES_CONTAINER}"; then
  echo "${POSTGRES_CONTAINER} is not running. Start the RedMIS infra: ~/dev/jsc/jsc-redmis/scripts/docker-infra-up.sh" >&2
  exit 1
fi

if [[ -z "$(psql_admin -At -c "select 1 from pg_roles where rolname = '${OWNER_ROLE}'")" ]]; then
  psql_admin -c "CREATE ROLE ${OWNER_ROLE} LOGIN PASSWORD '${OWNER_ROLE}'"
fi

if [[ -z "$(psql_admin -At -c "select 1 from pg_database where datname = '${DATABASE}'")" ]]; then
  psql_admin -c "CREATE DATABASE ${DATABASE} OWNER ${OWNER_ROLE}"
fi

psql_admin -d "${DATABASE}" -q < "${ROOT}/docker/postgres/01-app-role.sql"
