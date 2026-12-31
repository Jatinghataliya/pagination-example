# Product pagination API

Spring Boot 3.4 REST API with Page, Offset, Keyset, and bidirectional Cursor
pagination for PostgreSQL.

## Run

1. Create a PostgreSQL database and apply `src/main/resources/schema.sql`.
2. Set `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD` as needed.
3. Set `PAGINATION_CURSOR_SECRET` to at least 32 UTF-8 bytes. Keep this value
   private and stable while issued cursors need to remain valid.
4. Run `mvn spring-boot:run`.

The application validates the existing database schema at startup; it does not
automatically execute the DDL.

## Swagger / OpenAPI

After starting the application, open
`http://localhost:8080/swagger-ui/index.html` for the interactive Swagger UI.
The generated OpenAPI JSON is available at `http://localhost:8080/v3/api-docs`.
The UI documents all four pagination endpoints, their shared filters, request
parameters, and response schemas.

## Docker

Build the image from the project root:

```shell
docker build -t pagination-api .
```

Apply `src/main/resources/schema.sql` to a reachable PostgreSQL database before
starting the container. Then run it, providing database connection settings
and a private cursor-signing secret of at least 32 UTF-8 bytes:

```powershell
docker run --rm -p 8080:8080 `
  -e "DATABASE_URL=jdbc:postgresql://host.docker.internal:5432/products" `
  -e "DATABASE_USERNAME=postgres" `
  -e "DATABASE_PASSWORD=your-database-password" `
  -e "PAGINATION_CURSOR_SECRET=replace-with-a-private-secret-of-at-least-32-bytes" `
  pagination-api
```

Use the database hostname reachable from the container. Do not put production
database passwords or cursor secrets in source control or image build
arguments; provide them through your deployment platform's secret management.
The image uses a Java 21 JRE and runs the application as a non-root user.

## Project structure

Java code is grouped by application responsibility:

```text
src/main/java/com/example/pagination/
├── controller/   # REST endpoint mappings and request parameters
├── dto/          # Request/filter DTOs, response records, cursor payloads, sort config
├── entity/       # Immutable product row model
├── exception/    # API error handler and request/cursor exceptions
├── model/        # Domain enums and shared model types
├── repository/   # JDBC repositories and parameterized SQL queries
└── service/      # Pagination orchestration and cursor signing/verification
```

The application entry point remains in the root package so Spring component
scanning includes all of these packages.

Persistence uses Spring JDBC (`NamedParameterJdbcTemplate`), not JPA or
Hibernate. The application expects the PostgreSQL schema to be created from
`src/main/resources/schema.sql`; it does not run schema DDL automatically.

## Common query parameters

All four endpoints accept these optional filters and sort parameters:

| Parameter | Meaning | Example |
| --- | --- | --- |
| `category` | Exact category match (case-insensitive) | `category=electronics` |
| `status` | Product status: `ACTIVE` or `ARCHIVED` | `status=ACTIVE` |
| `minPrice` | Inclusive minimum price | `minPrice=10.00` |
| `maxPrice` | Inclusive maximum price | `maxPrice=250.00` |
| `sort` | Whitelisted sort field and direction | `sort=price,asc` |

Supported sort values are `createdAt,desc` (the default), `createdAt,asc`,
`price,asc`, and `price,desc`. Every ordering adds `id` in the same direction
as a tie-breaker, so equal sort values have deterministic order. Soft-deleted
products are excluded from all results. Invalid filters, sorts, or pagination
parameters return `400 Bad Request`. `minPrice` cannot exceed `maxPrice`.

Limits and page sizes default to 20 and must be between 1 and 100. Examples use
`curl.exe` (use `curl` on macOS/Linux).

## Page-based pagination

`GET /api/v1/products/page` uses a **1-based** `page` parameter and `size`.
The server converts `page` to Spring's zero-based page index. Page responses
include `totalItems` and `totalPages`.

```shell
curl.exe -G "http://localhost:8080/api/v1/products/page" `
  --data-urlencode "page=1" `
  --data-urlencode "size=20" `
  --data-urlencode "category=electronics" `
  --data-urlencode "status=ACTIVE" `
  --data-urlencode "sort=createdAt,desc"
```

Follow the returned `pagination.nextUrl` or `pagination.prevUrl` to navigate.
For example, the next page URL contains `page=2` and preserves the active
filters and sort order.

## Offset-based pagination

`GET /api/v1/products/offset` uses a zero-based row `offset` and `limit`.
This strategy also returns `totalItems` and `totalPages`.

```shell
curl.exe -G "http://localhost:8080/api/v1/products/offset" `
  --data-urlencode "offset=0" `
  --data-urlencode "limit=20" `
  --data-urlencode "minPrice=10" `
  --data-urlencode "maxPrice=250" `
  --data-urlencode "sort=price,asc"
```

Follow `pagination.nextUrl` / `pagination.prevUrl` to advance or go back. The
next offset is increased by the requested limit.

## Keyset (seek)-based pagination

`GET /api/v1/products/keyset` moves forward using the last row's sort value
and ID. To start, omit `afterId` and `afterSortValue`. To continue, pass both
values from the last item in the response: the service-generated `nextUrl`
already contains them. For `sort=price,asc`, the sort value is a decimal; for
`sort=createdAt,desc`, it is an ISO-8601 `Instant`.

```shell
# First slice
curl.exe -G "http://localhost:8080/api/v1/products/keyset" `
  --data-urlencode "limit=20" `
  --data-urlencode "category=electronics" `
  --data-urlencode "sort=price,asc"

# Next slice: use the afterId and afterSortValue from pagination.nextUrl
curl.exe -G "http://localhost:8080/api/v1/products/keyset" `
  --data-urlencode "limit=20" `
  --data-urlencode "category=electronics" `
  --data-urlencode "sort=price,asc" `
  --data-urlencode "afterId=550e8400-e29b-41d4-a716-446655440000" `
  --data-urlencode "afterSortValue=49.9900"
```

Keyset results include `hasNext` and `hasPrev` and a `nextUrl` when another
forward slice exists. This endpoint is forward-only: it does not return totals
or a backward keyset URL.

## Bidirectional cursor pagination

`GET /api/v1/products/cursor` uses an opaque, URL-safe Base64 cursor signed
with HMAC-SHA256. Omit `cursor` to fetch the first slice. Follow
`pagination.nextUrl` to move forward or `pagination.prevUrl` to move backward;
each URL carries its cursor and the active filters and sort. The token is
bound to those normalized filters and sort settings, so changing them while
reusing a cursor returns `400 Bad Request`.

```shell
# First slice
curl.exe -G "http://localhost:8080/api/v1/products/cursor" `
  --data-urlencode "limit=20" `
  --data-urlencode "category=electronics" `
  --data-urlencode "status=ACTIVE" `
  --data-urlencode "sort=price,asc"

# Follow the exact pagination.nextUrl from the previous response.
# Example shape (replace the cursor with the returned token):
curl.exe -G "http://localhost:8080/api/v1/products/cursor" `
  --data-urlencode "limit=20" `
  --data-urlencode "category=electronics" `
  --data-urlencode "status=ACTIVE" `
  --data-urlencode "sort=price,asc" `
  --data-urlencode "cursor=<opaque-next-cursor>"
```

The cursor response has `hasNext` and `hasPrev`; cursor fields and navigation
URLs are present only when the corresponding direction is available. The first
slice has no previous cursor. Cursor responses do not include totals.

## Response shape

All endpoints return a `data` array and `pagination` object. For example:

```json
{
  "data": [
    {
      "id": "550e8400-e29b-41d4-a716-446655440000",
      "name": "Example product",
      "category": "electronics",
      "price": 49.99,
      "status": "ACTIVE",
      "createdAt": "2025-01-01T10:00:00Z"
    }
  ],
  "pagination": {
    "strategy": "CURSOR",
    "limit": 20,
    "hasNext": true,
    "hasPrev": false,
    "nextCursor": "<opaque-signed-token>",
    "nextUrl": "/api/v1/products/cursor?sort=price,asc&category=electronics&status=ACTIVE&limit=20&cursor=<opaque-signed-token>"
  }
}
```

Null metadata fields are omitted in the actual JSON. `totalItems` and
`totalPages` are available for Page and Offset strategies only.

## Tests

`mvn test` runs the PostgreSQL Testcontainers integration tests. Docker must be
available; the tests are skipped when it is not.
