# Booking API

A production-style REST API for clinics, salons and studios to take appointments online.
Customers see live availability and book a slot; admins manage services, providers and the daily schedule.
**Double booking is impossible**, even when two people click "Book" at the same moment.

**Stack:** Java 21 · Spring Boot 4 · Spring Security (JWT) · PostgreSQL 16 · Flyway · JPA/Hibernate ·
OpenAPI/Swagger · Testcontainers · Docker · GitHub Actions

![Swagger UI](docs/screenshots/swagger-ui.png)

## Features

- **JWT auth** with two roles: `CUSTOMER` and `ADMIN`. Passwords hashed with BCrypt.
- **Services and providers** catalog (public read, admin write).
- **Live availability**: free start times for a provider, service and date, in 15-minute steps,
  within the provider's working hours, in the business time zone.
- **Booking and cancelling** with clear rules (future only, inside working hours, owner or admin can cancel).
- **No double booking, guaranteed by PostgreSQL**: an exclusion constraint on
  `(provider_id, tstzrange(starts_at, ends_at))` rejects overlapping bookings at the database level,
  and the API turns that into a friendly `409 Conflict`.
- **Fast at scale**: the availability query stays at ~0.15 ms on 1M appointments
  (see [docs/PERFORMANCE.md](docs/PERFORMANCE.md)).
- **Consistent errors** in RFC 9457 `application/problem+json`, with per-field validation messages.
- **Versioned schema** with Flyway migrations, `ddl-auto=validate` so the code and schema never drift.
- **Health check** at `/actuator/health`, interactive docs at `/swagger-ui.html`.

![API demo](docs/screenshots/api-demo.png)

## Run it

**With Docker (one command):**

```bash
docker compose up --build
# API: http://localhost:8080/swagger-ui.html
```

**Locally** (Java 21 and a PostgreSQL database named `bookings`):

```bash
export DB_URL=jdbc:postgresql://localhost:5432/bookings DB_USER=app DB_PASSWORD=app
./mvnw spring-boot:run     # or: mvn spring-boot:run
```

A first admin account is created on startup from `ADMIN_EMAIL` / `ADMIN_PASSWORD`
(defaults: `admin@example.com` / `Admin@12345`, change these outside local development).

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local `bookings` DB | PostgreSQL connection |
| `JWT_SECRET` | dev value | HS256 signing key, at least 32 bytes |
| `APP_TIMEZONE` | `Asia/Kolkata` | Business time zone for working hours |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | see above | First admin account |

## API at a glance

| Method | Path | Who | What |
|---|---|---|---|
| POST | `/api/auth/register` | anyone | Create a customer account, returns a JWT |
| POST | `/api/auth/login` | anyone | Email + password to JWT |
| GET | `/api/services`, `/api/providers` | anyone | Catalog |
| POST | `/api/services`, `/api/providers` | admin | Add to catalog |
| GET | `/api/providers/{id}/availability?serviceId=&date=` | anyone | Free start times |
| POST | `/api/appointments` | customer | Book |
| GET | `/api/appointments/me` | customer | My bookings (paged) |
| POST | `/api/appointments/{id}/cancel` | owner or admin | Cancel |
| GET | `/api/appointments?date=&providerId=` | admin | Day schedule (paged) |

Quick try with curl:

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"priya@example.com","password":"secret123","fullName":"Priya Sharma"}' | jq -r .accessToken)

curl "localhost:8080/api/providers/1/availability?serviceId=1&date=2027-01-15"

curl -X POST localhost:8080/api/appointments -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"providerId":1,"serviceId":1,"startsAt":"2027-01-15T10:00:00+05:30","notes":"First visit"}'
```

## Tests

```bash
mvn verify
```

Integration tests run against a **real PostgreSQL 16** in Docker via Testcontainers (no H2 shortcuts),
covering auth, roles, validation, availability maths, cancellation, and a concurrency test that fires
8 parallel bookings at the same slot and asserts exactly one succeeds. CI runs the same on every push.

![Tests](docs/screenshots/tests.png)

## Project layout

```
src/main/java/dev/hammad/booking
├── auth/          register, login, JWT issuing, users
├── catalog/       services and providers
├── appointment/   availability, booking, cancelling
├── common/        error handling (problem+json)
└── config/        security, OpenAPI, settings, admin seeding
src/main/resources/db/migration   Flyway SQL migrations
docs/PERFORMANCE.md               index design and 1M-row benchmark
```

## Design notes

- **Why an exclusion constraint instead of a lock or a "check then insert"?** Application-level checks
  race under load. The constraint makes the database the single source of truth; the application check
  is only there to return a nicer message in the common case.
- **Why `Instant` / `timestamptz` everywhere?** All times are stored in UTC and converted to the business
  time zone only for working-hours rules and the availability response.
- **Why DTO records?** Entities never leave the service layer, so lazy-loading and over-exposure bugs
  can't leak into responses.
