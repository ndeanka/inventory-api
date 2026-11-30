# inventory-api

Public showcase of how I structure a small **production-shaped** Spring Boot API:

**Spring Boot 4 · Java 21 · PostgreSQL · Redis · Flyway · Docker**

Not client code — a clean reference for inventory-style domain work (SKU, stock, price) with the same patterns I use on larger systems.

## Why these choices

| Decision | Rationale |
| :--- | :--- |
| Flyway + `ddl-auto: validate` | Schema changes are explicit and reviewable; Hibernate does not invent the database |
| Server-side catalog query | Search, stock/price filters, sorting and paging run in SQL (`Specification`), not in the client |
| Audit stamp + soft delete | Every row records who created, changed or deleted it; deleted items stay for audit but leave the catalog |
| `@Version` optimistic locking | Two people editing the same item cannot silently overwrite each other (`409`) |
| Redis cache on `GET /items/{id}` | Hot reads stay cheap; writes evict. A Redis outage degrades to database reads |
| `open-in-view: false` | Controllers never accidentally trigger lazy loads mid-response |
| Typed DTOs + validation | API contract stays clear; bad payloads fail at the edge |
| Bearer JWT from the identity provider (Auth0), authenticated by default | Only health/info and API docs are public; the API validates issuer and audience on every token |

## Run locally

### In Docker, on the RedMIS infrastructure

The API shares `jsc-postgres` (port 5436, database `inventory`) and `jsc-redis` with RedMIS and joins its `jsc-redmis_default` network.

```bash
~/dev/jsc/jsc-redmis/scripts/docker-infra-up.sh   # once, if the infra is not running
./scripts/docker-up.sh                            # prepares the database, builds and starts the API
./scripts/docker-down.sh
```

`docker-up.sh` runs `scripts/db-bootstrap.sh`, which creates the `inventory` owner role and database if missing and runs `docker/postgres/01-app-role.sql`, which creates the non-owner `inventory_app` role. Flyway then runs as the owner and the API runs as `inventory_app`.

API: `http://localhost:8080` (override with `API_PORT`) · Health: `/actuator/health` · Docs: `/swagger-ui.html`

Compose reads `APP_SECURITY_JWT_ISSUER` and `APP_SECURITY_JWT_AUDIENCE` from `.env` (copy `.env.example`). The issuer must match the token's `iss` claim exactly, including the trailing slash.

### App on the host, infrastructure in Docker

```bash
./scripts/db-bootstrap.sh                                # prepares the database only
cp application-local.example.yml application-local.yml   # gitignored; edit ports/credentials
./mvnw spring-boot:run
```

Set `application-local.yml` to the `localhost:5436` database as in the example. The example connects as `inventory_app` and migrates as `inventory`.

`application-local.yml` is read from the working directory. Without it, set `DATABASE_PASSWORD`, `APP_SECURITY_JWT_ISSUER` and `APP_SECURITY_JWT_AUDIENCE` (and optionally `DATABASE_URL`, `DATABASE_USER`, `REDIS_HOST`, `REDIS_PORT`) as environment variables.

### Redis in production

- The cache is only an optimisation: permissions are checked before every cache read, and a Redis outage falls back to the database.
- Use a private network, a password and TLS: `SPRING_DATA_REDIS_PASSWORD`, `SPRING_DATA_REDIS_SSL_ENABLED=true`.
- Configure Redis with `maxmemory-policy allkeys-lru` and no persistence, since every entry can be rebuilt from PostgreSQL.

## API

All `/api/**` routes require `Authorization: Bearer <access token>` from the identity provider. Interactive docs: `/swagger-ui.html`, spec: `/v3/api-docs`.

A signed-in user can call the API only after accepting an invitation, or after the first owner is created with `scripts/create-first-owner.sql`.

Each `/api/**` request is scoped to one organization. Send `X-Organization-Id: <uuid>`. If the user belongs to exactly one organization, the header can be omitted. A request for an organization the user does not belong to returns `403`. Roles: `OWNER` manages everything and invites owners; `MANAGER` manages items and stock and invites staff; `PHARMACIST` manages items and stock; `STAFF` adjusts stock only; `VIEWER` reads. A role that lacks the permission gets `403`. The app connects as the non-owner role `inventory_app`, and PostgreSQL row-level security enforces the isolation as a second layer.
| Method | Path | Notes |
| :--- | :--- | :--- |
| `GET` | `/api/v1/items` | Search / filter / sort / page (below) |
| `GET` | `/api/v1/items/{id}` | Cached in Redis per organization (30s TTL, `app.cache.items-ttl`) |
| `POST` | `/api/v1/items` | Create (`201` + `Location`) |
| `PATCH` | `/api/v1/items/{id}` | Update; send the `version` you loaded |
| `DELETE` | `/api/v1/items/{id}` | Soft delete (row kept, SKU freed) |
| `GET` | `/api/v1/invitations` | Pending invitations for the organization |
| `POST` | `/api/v1/invitations` | Invite an email with a role; the link is emailed, never returned. Re-inviting revokes the earlier link |
| `DELETE` | `/api/v1/invitations/{id}` | Revoke a pending invitation |
| `POST` | `/api/v1/invitations/accept` | Accept with the emailed token (no organization header needed) |
| `GET` | `/api/v1/members` | Everyone in the organization; owners and managers only |
| `GET` | `/api/v1/me` | Organizations the signed-in user belongs to (no organization header needed) |

### Invitations

Sign-up is invite-only. An invitation is valid for 7 days and single-use; only its SHA-256 hash is stored. Accepting requires the identity provider to send a **verified** email equal to the invited address, otherwise the API returns `403`. The claim names default to `email` and `email_verified`; for Auth0 access tokens, add a post-login Action that copies both into a namespaced claim and set `APP_SECURITY_JWT_EMAIL_CLAIM` and `APP_SECURITY_JWT_EMAIL_VERIFIED_CLAIM` to match.

Invitations are emailed through **Postmark**. Set `POSTMARK_SERVER_TOKEN` and `APP_EMAIL_FROM` (a sender verified in Postmark) and `APP_EMAIL_INVITATION_ACCEPT_URL` (the admin page that reads `?token=`). Without a token, creating an invitation returns `503` and nothing is stored. A Postmark failure also returns `503` and rolls the invitation back.

### First owner of a pharmacy

Nobody can invite until an owner exists. Create the pharmacy and its owner once, using the owner's Auth0 user id (`sub`) and verified email:

```bash
docker exec -i jsc-postgres psql -U postgres -d inventory \
  -v org_name='Pharmacy name' -v owner_sub='auth0|user-id' -v owner_email='owner@pharmacy.example' \
  < scripts/create-first-owner.sql
```

### Catalog query

`GET /api/v1/items` accepts optional parameters; invalid values fall back to defaults.

| Param | Values | Default |
| :--- | :--- | :--- |
| `q` | text matched against SKU and name (case-insensitive) | — |
| `stock` | `all`, `in`, `low` (1–5), `out` | `all` |
| `min`, `max` | inclusive unit-price bounds | — |
| `sort` | `sku`, `name`, `quantityOnHand`, `unitPrice` | newest first |
| `dir` | `asc`, `desc` | `asc` |
| `page` | 1-based; past the end returns the last page | `1` |
| `size` | `5`, `10`, `25` | `10` |

Response: `{ "items": [...], "page": 1, "size": 10, "total": 42 }`.

### Example

```bash
curl -s -H "Authorization: Bearer $TOKEN" -H "X-Organization-Id: $ORG" -X POST http://localhost:8080/api/v1/items \
  -H 'Content-Type: application/json' \
  -d '{
    "sku": "SKU-100",
    "name": "Amoxicillin 500mg",
    "quantityOnHand": 120,
    "unitPrice": 4.50
  }'

curl -s -H "Authorization: Bearer $TOKEN" -H "X-Organization-Id: $ORG" 'http://localhost:8080/api/v1/items?q=amox&stock=in&sort=unitPrice&dir=desc'
```

### Errors

| Status | When |
| :--- | :--- |
| `400` | Validation failure (with field details), malformed JSON, invalid id |
| `401` | Missing, expired, or wrong-audience token |
| `404` | Unknown item or path |
| `405` / `415` | Unsupported method / media type |
| `409` | Duplicate SKU, or the item changed since it was loaded (stale `version`) |
| `500` | Unexpected failure (logged; no internals in the response) |

## Layout

```text
src/main/java/com/ndeanka/inventory/
  item/
    controllers/   # REST endpoints
    dtos/          # request/response records, catalog query
    entities/      # JPA entities
    repositories/  # Spring Data repositories + specifications
    services/      # ItemService interface + ItemServiceImpl
  config/          # security, JWT, cache, OpenAPI, exception mapping
  invitation/      # invite, email and accept flow
  common/          # AuditStamp, domain errors, API error body
src/main/resources/db/migration/
  V1__create_items.sql
  V2__add_item_version.sql
  V3__item_audit_and_soft_delete.sql
```

## Tests

```bash
./mvnw test
```

Unit tests cover the service and controller. Integration tests (`InventoryApiTest`, `ItemCatalogQueryTest`) run against a real PostgreSQL via Testcontainers, so **Docker must be running**.

## What this is not

- Multi-tenancy or role-based permissions (add when the audience needs it)
- Event bus / outbox (see a companion RabbitMQ sample later)
- A copy of private pharmacy systems — patterns only

## Author

[William Mlula](https://github.com/ndeanka) · full-stack · Angular · Spring Boot · Laravel
