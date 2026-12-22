# ReserveHub – Office Meeting Room Booking System

A 4-day MVP office meeting room booking platform built as three independent Spring Boot
microservices behind a Spring Cloud Gateway, with an Angular 18 frontend. Implements PRD FR-01
through FR-06 and the TRD's architecture, concurrency, idempotency, and security specification.

## Architecture

```
Angular 18+ SPA (4200)
        │
api-gateway (8080) ── Spring Cloud Gateway, CORS, HS256 JWT auth, X-Request-Id
   │ owns auth_db      │                              │
   │ (5435)            │ /api/rooms, /api/locations   │ /api/bookings
   │                    ▼                              ▼
   │         room-catalog-service (8081)     booking-service (8082)
   │              owns room_catalog_db          owns booking_db
   │              (5433)                        (5434)
   │                    ▲ sync REST slot validation (RestClient) │
   │                    └───────────────────────────────────────┘
```

Each Spring Boot service owns a private PostgreSQL 16 database with its own Flyway migration
history and its own database role/credentials. No service queries another service's database
directly; `booking-service` validates rooms/slots via a synchronous REST call to
`room-catalog-service` before writing a booking.

### Intentional deviation from the TRD: a third database for auth

The original TRD specifies exactly two databases (`room_catalog_db`, `booking_db`) with
stateless, seed-only JWT login and no registration. This build also includes **register** and
**logout**, which was requested beyond the TRD's scope. Supporting persistent registration
without violating the "exactly two databases" rule was not possible, so — after explicit
confirmation — a third isolated database, `auth_db`, was added, owned exclusively by
`api-gateway`. This is the only deviation from the original architecture documents; everything
else follows the TRD precisely. `logout` is a client-side session clear (JWTs are stateless and
cannot be server-side revoked in this MVP) — the endpoint exists mainly for API symmetry and to
confirm the request was authenticated.

### Key design decisions carried over from the TRD

- **ADR-1 — Cross-database slot availability composition**: `room-catalog-service` never calls
  `booking-service` (would create a circular dependency). Angular fetches catalog slots and
  occupied slots in parallel (`forkJoin`) and merges them client-side.
- **ADR-2 — Denormalized booking snapshots**: `bookings` rows copy `room_name`, `location_code`,
  `venue_timezone`, `slot_date`, `slot_start_utc`, `slot_end_utc` from the catalog validation
  response at booking time, so My Bookings / daily schedule render with zero fan-out calls.
- **ADR-3 — Synchronous validation outside the DB transaction**: the RestClient call to
  `room-catalog-service` happens before `booking-service` opens its write transaction, so a slow
  or unavailable catalog service never starves the HikariCP pool.
- **Atomic booking guarantee**: a PostgreSQL **partial unique index**
  (`uq_bookings_active_room_slot` on `(room_id, slot_id) WHERE status = 'CONFIRMED'`) is the sole
  source of truth for "is this slot taken" — not application-level locks — so correctness holds
  even with multiple `booking-service` instances.
- **Idempotency**: `Idempotency-Key` + a canonical SHA-256 request hash are enforced by a second
  unique index. A `DataIntegrityViolationException` after insert is inspected for its PostgreSQL
  constraint name; whichever constraint fired, the code re-reads by idempotency key first, so a
  concurrent duplicate-click race always resolves to a replay rather than a spurious conflict (see
  "Bugs found during build" below).

## Project structure

```
office-meeting-room-booking/
├── api-gateway/             # Spring Cloud Gateway, JWT auth, auth_db
├── room-catalog-service/    # Locations, rooms, fixed time slots, room_catalog_db
├── booking-service/         # Atomic booking, idempotency, cancellation, booking_db
├── frontend/                # Angular 18 standalone app
├── pgadmin/servers.json     # Pre-configured pgAdmin connections to all 3 databases
├── docker-compose.yml       # 3 isolated Postgres 16 containers + pgAdmin
├── .env.example
└── README.md
```

## Browsing the databases visually (pgAdmin)

`docker compose up -d` also starts a `pgadmin` container, pre-configured with all three
databases. Open **http://localhost:5050** and log in with:

- Email: `admin@reservehub.example.com`
- Password: `pgadmin_dev_password`

(This is the pgAdmin login, not a database password.) In the left tree under the **ReserveHub**
group you'll see all three servers already registered — `auth_db`, `room_catalog_db`, and
`booking_db`. The first time you expand one, pgAdmin asks for *that database's* password (from
the table in `.env.example` — e.g. `auth_app` / `auth_dev_password` for `auth_db`); check "Save
password" so it doesn't ask again. This is a dev-only convenience and isn't part of the
application architecture itself.

## Demo credentials

| Email | Password | Role |
|---|---|---|
| `employee@demo.internal` | `Employee@123` | EMPLOYEE |
| `employee2@demo.internal` | `Employee2@123` | EMPLOYEE |
| `admin@demo.internal` | `Admin@123` | OFFICE_ADMIN |

All three are seeded idempotently on `api-gateway` startup (BCrypt-hashed, never plaintext). The
login screen also offers one-click demo account buttons and a **Create account** tab for
self-service registration (new accounts are always `EMPLOYEE`).

## Running it

### 1. Prerequisites

- Java 21 (this build was developed/tested against a JDK 21 install; point `JAVA_HOME` at it)
- Maven 3.9+
- Node.js 20+ / npm
- Docker (or a Docker-compatible engine — see note below)

### 2. Start the databases

```bash
cd office-meeting-room-booking
docker compose up -d
```

This starts `postgres-catalog` (5433), `postgres-booking` (5434), and `postgres-auth` (5435),
each with a health check and a dedicated named volume.

> **Podman note**: if `docker compose`/Testcontainers can't reach a sandboxed or
> enterprise-hardened Docker Desktop engine, a Podman machine works as a drop-in Docker-API-
> compatible backend: `podman machine start`, then `export DOCKER_HOST="npipe:////./pipe/podman-machine-default"`
> (Windows) before running Maven/Docker commands. This is exactly how the automated integration
> tests were run in this environment.

### 3. Start the three Spring Boot services (separate terminals)

```bash
cd room-catalog-service && mvn spring-boot:run   # port 8081
cd booking-service       && mvn spring-boot:run   # port 8082
cd api-gateway           && mvn spring-boot:run   # port 8080
```

Each service runs its own Flyway migrations and idempotent startup seeding automatically.

### 4. Start the frontend

```bash
cd frontend
npm install
npm start            # ng serve, http://localhost:4200
```

Open `http://localhost:4200`.

### 5. Environment variables

Copy `.env.example` to `.env` and adjust if you change any ports/credentials. Defaults in every
`application.yml` match `.env.example` exactly, so the system runs out of the box with no `.env`
file at all.

## Tests executed and actual results

All commands below were run in this environment. Testcontainers ran against a Podman machine
(see the note above) because the sandboxed Docker Desktop engine rejected direct API clients;
`docker compose` (the CLI) worked fine throughout.

| Suite | Command | Result |
|---|---|---|
| `room-catalog-service` (JUnit 5 + Testcontainers Postgres 16) | `mvn test` | **7/7 passed** — locations/rooms listing, 401 without identity headers, employee forbidden from `POST /api/rooms`, admin create + duplicate-name 409, slot validation contract, **UTC midnight-boundary slot test** (17:30–18:30 PST slot persists `start_time_utc` on the next UTC day but still returns under its local venue date) |
| `booking-service` (JUnit 5 + Testcontainers Postgres 16 + WireMock) | `mvn test` | **10/10 passed**, including the required release gate: **`BookingConcurrencyIntegrationTest`** — 20 threads racing the same room+slot via `CountDownLatch` → exactly 1×201 Created, 19×409 Conflict, 0×500, exactly 1 CONFIRMED row in `booking_db`, cancelling the winner releases the slot, a follow-up booking then succeeds. Plus `BookingIdempotencyIntegrationTest` (sequential replay, payload-mismatch 422, 5-thread concurrent same-key race) and `BookingCatalogResilienceTest` (catalog 404→404, inactive/past slot→400, catalog timeout >2s→503, employee forbidden from `scope=LOCATION`, employee forbidden from cancelling another employee's booking) |
| `api-gateway` (JUnit 5 + Testcontainers Postgres 16 + WireMock + WebTestClient) | `mvn test` | **17/17 passed** — JWT sign/verify/expiry/wrong-secret, login/register/logout happy & error paths, duplicate email 409, weak-password 400, and — critically — proof that the gateway strips a client-supplied `X-User-Email`/`X-User-Role` and replaces it with the verified JWT identity before forwarding, plus role gating on `POST /api/rooms` |
| Angular unit tests (Jasmine/Karma, headless Chrome) | `npm test -- --watch=false --browsers=ChromeHeadless` | **22/22 passed** — `VenueTimePipe`/`VenueDatePipe` timezone formatting, `AuthSessionService`, `BookingIntentService` idempotency-key lifecycle, `authGuard`/`adminRoleGuard`, `jwtAuthInterceptor` |
| Playwright E2E (real Chromium, against the full live stack: 3 Postgres containers + 3 Spring Boot services + `ng serve`) | `npx playwright test` | **2/2 passed** — full employee journey (login → search → book → confirmation with reference → My Bookings → cancel → status flips to CANCELLED, zero browser console errors) and the admin journey (employee blocked from `/admin`, admin creates a room, daily schedule renders) |

### Manual end-to-end verification (via `curl`, before the Playwright suite existed)

Also manually verified directly against the running stack: login for all three demo accounts,
wrong-password 401, identity-header spoofing stripped by the gateway, CORS preflight, register →
login → logout, admin room creation, full book → idempotent replay → payload-mismatch 422 →
competing-employee 409 → cancel → slot-released → re-booked flow, and role-gated `scope=LOCATION`
access.

## Bugs found and fixed during this build

Two real defects were caught by the automated/E2E tests above, not anticipated in advance:

1. **Gateway logout shipped unauthenticated.** `/api/auth/logout` has no configured Gateway
   route (it's served locally by `AuthController`), but the original JWT filter was a Spring
   Cloud Gateway `GlobalFilter`, which **only runs for requests that match a Route**. Logout
   silently bypassed authentication entirely. Fixed by converting the filter to a plain
   `WebFilter`, which runs in the WebFlux pipeline for every request regardless of routing.
2. **Login/register CORS preflight failed in the browser.** `spring.cloud.gateway.globalcors`
   has the same limitation — it only decorates gateway-routed paths, not locally-handled
   `/api/auth/**`. Fixed by replacing it with an explicit `CorsWebFilter` bean that applies to
   `/**` uniformly.
3. **Concurrent same-idempotency-key races could wrongly return 409.** When two requests share
   both the same room+slot *and* the same `Idempotency-Key` (a genuine duplicate-click retry),
   PostgreSQL can fail either unique constraint first depending on internal index-check order.
   The original code only treated `uq_bookings_idempotency_key` violations as "re-read and
   replay" — an `uq_bookings_active_room_slot` violation was always treated as a hard conflict,
   even when the loser's own key matched the winner's row. Fixed by always re-reading by
   idempotency key first on any constraint violation, regardless of which constraint fired.

## Known limitations (consistent with the TRD's own "post-MVP deferrals")

- Shared-secret HS256 JWTs with seeded/self-registered accounts — fine for this local MVP, not a
  substitute for real SSO/OIDC before any production rollout.
- `logout` cannot revoke a JWT server-side (stateless tokens, no session store) — it only
  confirms the request was authenticated; the client is responsible for discarding the token.
- Renaming a room does not retroactively update historical booking snapshots (denormalized by
  design — see ADR-2).
- No recurring meetings, multi-room holds, waitlists, calendar/email integrations, or caching
  layer — explicitly out of scope per the TRD.
- Admin room creation always creates a brand-new room; there is no edit/update-room endpoint.
