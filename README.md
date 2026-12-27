# HelpDesk Pro

A support-ticket system. Customers raise tickets, support agents work them through a lifecycle, and admins manage who is an agent. It's built as a **Spring Boot REST API** with **JWT security** and a **plain HTML/CSS/JavaScript frontend** served by the same app.

> Week 3 capstone of the Java backend bootcamp: Spring Security, ticket lifecycle, scheduling, logging, Actuator, 12-factor config, tests, CI, Docker and an AWS deployment design.

## Features

| Who | Can do |
|---|---|
| **User** (customer) | Register, log in, raise tickets, reply, cancel an open ticket, confirm a fix (close) or reopen if it isn't fixed. Sees **only their own** tickets. |
| **Agent** | See the whole queue with live stats, filter/search/sort, start work (auto-assigns), resolve, send back, reassign, change priority, reply. |
| **Admin** | Everything an agent can do, plus promote and demote users. Can see Actuator metrics. |

- **Ticket lifecycle:** `OPEN → IN_PROGRESS → RESOLVED → CLOSED`. Moves that skip a step are rejected with `409 Conflict`.
- **Audit trail:** every status, assignee and priority change is written into the ticket's conversation.
- **Auto-close job:** tickets left `RESOLVED` for 3 days (configurable) are closed automatically every hour.
- **Optimistic locking:** if two agents edit the same ticket at once, the second gets a `409` instead of silently overwriting the first.
- **Observability:** each request gets an `X-Request-Id` that appears in every log line; Actuator health, info and metrics.

## Tech stack

Java 21 · Spring Boot 3.5 (Web, Data JPA, Security, Validation, Actuator) · PostgreSQL 16 · Flyway · JJWT · BCrypt · springdoc-openapi (Swagger UI) · JUnit 5, Mockito, MockMvc · H2 (dev and tests) · Docker · GitHub Actions

## Run it

### Option A: quickest, no database to install

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

This uses an in-memory H2 database, so data resets on restart. Open **http://localhost:8080**.

### Option B: with PostgreSQL (the real setup)

```bash
# once, in psql as the postgres user:
CREATE USER helpdesk WITH PASSWORD 'helpdesk';
CREATE DATABASE helpdesk OWNER helpdesk;

# then
mvn spring-boot:run
```

Flyway creates the tables on first start.

### Option C: Docker (PostgreSQL + app together)

```bash
docker compose up --build
```

In IntelliJ, open the folder as a Maven project and run `HelpDeskProApplication`. For Option A, add `dev` under **Active profiles** in the run configuration.

### Demo accounts

On an empty database the app creates demo data. The password for every account is **`Password1!`**.

| Email | Role |
|---|---|
| admin@helpdesk.local | Admin |
| priya@helpdesk.local, marco@helpdesk.local | Agent |
| sam@example.com, jordan@example.com | User |

The login page has one-click buttons for these. To turn demo data off, set `SEED_DEMO_DATA=false`.

## Useful URLs

| URL | What |
|---|---|
| http://localhost:8080 | The frontend |
| http://localhost:8080/swagger-ui.html | Interactive API docs. Log in, then click **Authorize** and paste the token |
| http://localhost:8080/actuator/health | Health check (public) |
| http://localhost:8080/actuator/metrics | Metrics (admin token required) |

## API overview

| Method & path | Who | Purpose |
|---|---|---|
| `POST /api/auth/register` | anyone | Create a USER account, returns a JWT |
| `POST /api/auth/login` | anyone | Returns a JWT |
| `GET /api/auth/me` | logged in | Current user |
| `GET /api/tickets?status=&priority=&q=&assignedToMe=&sort=&page=&size=` | logged in | Paged list (users see only their own) |
| `POST /api/tickets` | logged in | Raise a ticket → `201 Created` + `Location` |
| `GET /api/tickets/{id}` | owner / staff | Ticket, plus the actions you're allowed to take |
| `PATCH /api/tickets/{id}/status` | owner (limited) / staff | Move through the lifecycle |
| `PATCH /api/tickets/{id}/assignee` | staff | Assign or unassign |
| `PATCH /api/tickets/{id}/priority` | staff | Change priority |
| `GET, POST /api/tickets/{id}/comments` | owner / staff | Conversation |
| `GET /api/tickets/stats` | staff | Dashboard counts |
| `GET /api/users/staff` | staff | Agents and admins (for assigning) |
| `GET /api/users`, `PATCH /api/users/{id}/role` | admin | User management |

Errors are returned as RFC 7807 problem JSON with the right status: `400` validation (with per-field `errors`), `401` not logged in or wrong password, `403` not allowed, `404` not found (including other users' tickets), `409` illegal state change or stale update.

Example:

```bash
TOKEN=$(curl -s localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"sam@example.com","password":"Password1!"}' | jq -r .token)

curl -s localhost:8080/api/tickets -H "Authorization: Bearer $TOKEN" | jq
```

## Configuration (environment variables)

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | 8080 | HTTP port |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | local `helpdesk` DB | PostgreSQL connection |
| `JWT_SECRET` | dev-only value | HMAC key, at least 32 characters. **Always set this outside your laptop.** |
| `JWT_TTL` | `PT8H` | Token lifetime (ISO-8601 duration) |
| `AUTO_CLOSE_AFTER` | `P3D` | How long a ticket stays resolved before auto-close |
| `AUTO_CLOSE_CRON` | `0 0 * * * *` | When the auto-close job runs |
| `SEED_DEMO_DATA` | `true` | Create demo users and tickets on an empty DB |

## Project structure

```
src/main/java/com/helpdeskpro
├── config/        properties, request-id logging filter, OpenAPI
├── domain/        JPA entities (User, Ticket, Comment) and enums (lifecycle lives in TicketStatus)
├── repository/    Spring Data repositories (entity graphs avoid N+1 on lists)
├── service/       business rules: AuthService, TicketService, UserService
├── security/      JWT issue/verify, auth filter, security config
├── web/           REST controllers + DTOs (entities never leave the service layer)
├── exception/     problem-detail error handling
├── scheduling/    auto-close job
└── seed/          demo data
src/main/resources
├── db/migration/  Flyway SQL
└── static/        frontend: index.html, css/app.css, js/app.js
```

## Tests

```bash
mvn test
```

- `TicketStatusTest`: lifecycle rules and timestamps
- `TicketServiceTest`: business rules with Mockito (who may do what)
- `ApiIntegrationTest`: full HTTP → security → DB journeys with MockMvc
- `AutoCloseJobTest`: the scheduled job against a real database

## Deployment

See [docs/aws-deployment.md](docs/aws-deployment.md) for the AWS design: ECS Fargate behind an ALB, RDS PostgreSQL, Secrets Manager and CloudWatch.
