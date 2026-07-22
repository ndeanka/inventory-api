# inventory-api

Public showcase of how I structure a small **production-shaped** Spring Boot API:

**Spring Boot 4 · Java 21 · PostgreSQL · Redis · Flyway · Docker**

Not client code — a clean reference for inventory-style domain work (SKU, stock, price) with the same patterns I use on larger systems.

## Why these choices

| Decision | Rationale |
| :--- | :--- |
| Flyway + `ddl-auto: validate` | Schema changes are explicit and reviewable; Hibernate does not invent the database |
| Redis cache on `GET /items/{id}` | Hot reads stay cheap; writes evict so stock does not go stale in cache |
| `open-in-view: false` | Controllers never accidentally trigger lazy loads mid-response |
| Typed DTOs + validation | API contract stays clear; bad payloads fail at the edge |
| HTTP Basic on `/api/**` | Stateless auth at the edge; health stays public for probes |
| Docker Compose | Same Postgres/Redis topology locally and in demos |

## Run locally

```bash
docker compose up --build
```

API: `http://localhost:8080`

Health (open): `http://localhost:8080/actuator/health`

Default demo credentials: `demo` / `demo` (override with `API_USERNAME` / `API_PASSWORD`).

### Without rebuilding the app image

```bash
docker compose up -d db redis
./mvnw spring-boot:run
```

## API

All `/api/**` routes require HTTP Basic auth. Actuator health/info stay open.

| Method | Path | Notes |
| :--- | :--- | :--- |
| `GET` | `/api/v1/items` | List |
| `GET` | `/api/v1/items/{id}` | Cached in Redis (5m TTL) |
| `POST` | `/api/v1/items` | Create (`201` + `Location`) |
| `PUT` | `/api/v1/items/{id}` | Update + cache eviction |
| `DELETE` | `/api/v1/items/{id}` | Delete + cache eviction |

### Example

```bash
curl -s -u demo:demo -X POST http://localhost:8080/api/v1/items \
  -H 'Content-Type: application/json' \
  -d '{
    "sku": "SKU-100",
    "name": "Amoxicillin 500mg",
    "quantityOnHand": 120,
    "unitPrice": 4.50
  }'
```

Duplicate SKUs return `409 Conflict`. Validation failures return `400` with field details.

## Layout

```text
src/main/java/com/ndeanka/inventory/
  item/       # entity, repo, service, controller, DTOs
  config/     # cache + exception mapping
  common/     # domain errors + API error body
src/main/resources/db/migration/
  V1__create_items.sql
```

## Tests

```bash
./mvnw test
```

Controller + service unit/slice tests cover create, get, duplicate SKU, and conflict mapping. Full stack: `docker compose up --build`.

## What this is not

- Auth / multi-tenancy (add when the audience needs it)
- Event bus / outbox (see a companion RabbitMQ sample later)
- A copy of private pharmacy systems — patterns only

## Author

[William Mlula](https://github.com/ndeanka) · full-stack · Angular · Spring Boot · Laravel
