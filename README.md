# Vanguard Mutual Insurance — Claim Verification & Settlement Engine

Microservices project for Vanguard Mutual: validates policy coverage, takes in
claims, and executes settlement payouts. The six independent Spring Boot Maven
projects are grouped under `backend/` and share one PostgreSQL database,
`vanguard-mutual`.

## Architecture

```
                    ┌────────────────────┐
                    │   Eureka Server     │  (service registry)
                    │   localhost:9000    │
                    └─────────▲──────────┘
                              │ register / discover
        ┌─────────────────────┼─────────────────────┬─────────────────┐
        │                     │                     │                 │
┌───────┴──────┐      ┌───────┴──────┐      ┌───────┴──────┐  ┌───────┴──────┐
│ Auth Service │      │Policy Service│      │ Claim Service│  │  Settlement  │
│    :8081     │      │    :8082     │◄─────┤    :8083     │─►│Service :8084 │
└──────────────┘      └──────────────┘      └──────────────┘  └──────────────┘
        ▲                     ▲                     ▲                 ▲
        └─────────────────────┴──────────┬──────────┴─────────────────┘
                                          │
                                ┌─────────┴─────────┐
                                │   API Gateway      │
                                │    :8080           │
                                └─────────┬──────────┘
                                          │
                                     Client / Adjuster / Policyholder
```

* **api-gateway** — single entry point. Routes `/{SERVICE-NAME}/**`
  (e.g. `/AUTH-SERVICE/auth/**`, `/POLICY-SERVICE/policies/**`,
  `/CLAIM-SERVICE/claims/**`, `/SETTLEMENT-SERVICE/settlements/**`) by looking
  up Eureka instances via `DiscoveryClient` and round-robining per service
  across every running instance while preserving downstream HTTP status codes.
* **eureka-server** — service registry every other service registers with
  and discovers peers through.
* **auth-service** — registers policyholders/adjusters/admins and issues
  JWTs (HS256) carrying `username` + `role`.
* **policy-service** — owns the `policy` table. CRUD for policies, and the
  endpoint Claim Service checks coverage against.
* **claim-service** — owns the `claim` table. On submission it calls
  **Policy Service** to validate coverage (Claim → Policy). On approval it
  calls **Settlement Service** to create a payout record (Claim → Settlement).
* **settlement-service** — owns the `settlement` table and executes payouts.

Every service except Auth is an OAuth2 **resource server** that validates the
JWT locally using a shared HMAC secret (`jwt.secret` in each
`application.properties` — keep these identical across services). The Gateway
itself does not validate tokens; it just routes and load-balances, exactly
like the brief asks.

## Database setup

All services point at one Postgres database. Create it once:

```sql
CREATE DATABASE "vanguard-mutual";
```

Every `application.properties` is already set to:

```
spring.datasource.url=jdbc:postgresql://localhost:5432/vanguard-mutual
spring.datasource.username=postgres
spring.datasource.password=32055
```

`spring.jpa.hibernate.ddl-auto=update` means Hibernate creates the `users`,
`policy`, `claim`, and `settlement` tables automatically the first time each
service starts — matching the schema in the brief (`policy_id`, `user_id`,
`coverage_amount`, `policy_status`, `claim_id`, `policy_id`, `claim_amount`,
`status`, `settlement_id`, `claim_id`, `approved_amount`, `payment_status`).

If your Postgres username/password differ, update all four
`application.properties` files (auth, policy, claim, settlement — gateway and
eureka don't touch the DB).

## Build & run order

From each service folder under `backend/`:

```bash
mvn clean install
```

Then start them **in this order** (each in its own terminal), giving each a
few seconds to register with Eureka before starting the next:

1. `backend/eureka-server` → `mvn spring-boot:run` (check http://localhost:9000)
2. `backend/policy-service`
3. `backend/claim-service`
4. `backend/settlement-service`
5. `backend/auth-service`
6. `backend/api-gateway` (check http://localhost:9000 — all five should show as `UP`)

All client traffic goes through the gateway at `http://localhost:8080`.

## End-to-end test flow

```bash
# 1. Register an admin (id=1, creates a policy) and a policyholder (id=2, files a claim)
curl -X POST http://localhost:8080/AUTH-SERVICE/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"admin1","password":"pass123","role":"ADMIN"}'

curl -X POST http://localhost:8080/AUTH-SERVICE/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"holder1","password":"pass123","role":"POLICYHOLDER"}'

# 2. Log in as admin, capture the token
ADMIN_TOKEN=$(curl -s -X POST http://localhost:8080/AUTH-SERVICE/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin1","password":"pass123"}' | python3 -c "import sys,json;print(json.load(sys.stdin)['token'])")

# 3. Create a policy (coverage $10,000, ACTIVE) for holder1 (userId=2 from step 1)
curl -X POST http://localhost:8080/POLICY-SERVICE/policies \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"userId":2,"coverageAmount":10000,"policyStatus":"ACTIVE"}'

# 4. Log in as the policyholder
HOLDER_TOKEN=$(curl -s -X POST http://localhost:8080/AUTH-SERVICE/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"holder1","password":"pass123"}' | python3 -c "import sys,json;print(json.load(sys.stdin)['token'])")

# 5. Submit a claim against policy_id=1 (assuming that's the id returned in step 3)
curl -X POST http://localhost:8080/CLAIM-SERVICE/claims \
  -H "Authorization: Bearer $HOLDER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"policyId":1,"claimAmount":4000}'
# -> Claim Service calls Policy Service; status becomes VALIDATED or REJECTED

# 6. Adjuster (admin here) approves the claim -> Claim Service calls Settlement Service
curl -X POST http://localhost:8080/CLAIM-SERVICE/claims/1/approve \
  -H "Authorization: Bearer $ADMIN_TOKEN"

# 7. Execute the payout
curl -X POST http://localhost:8080/SETTLEMENT-SERVICE/settlements/1/pay \
  -H "Authorization: Bearer $ADMIN_TOKEN"
```

## Load balancing / scaling out

Start a second instance of any service on a different port, e.g.:

```bash
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8092
```

It registers under the same Eureka application name (e.g. `POLICY-SERVICE`).
The Gateway's Eureka `DiscoveryClient` round-robin forwarding (`/POLICY-SERVICE/...`)
and Claim Service's `@LoadBalanced RestTemplate` will then round-robin requests
across both instances with no code changes.

## Testing

Each service ships with `spring-boot-starter-*-test` dependencies. Add
`@SpringBootTest` / `@WebMvcTest` classes per service under
`src/test/java` as you build out coverage (a starter `*ApplicationTests`
class is a natural place to begin — none is included here, so add one when
you write your first test).

## Docker Deployment (Full Stack)

All six Spring Boot microservices, PostgreSQL, and the React/Nginx frontend can
be built and run together with Docker Compose:

```bash
# Optional: copy .env.example to .env and customize passwords / JWT_SECRET / FRONTEND_PORT
cp .env.example .env

# Build and start all containers (Postgres -> Eureka -> Domain Services -> Gateway -> Frontend)
docker compose up --build -d
```

The Compose file builds each backend image from its corresponding
`backend/<service>` directory.

Once healthy (give Eureka ~20–30 seconds for all services to register):

* **Frontend Console (Nginx + API proxy):** http://localhost:3000 (set `FRONTEND_PORT=80` on cloud VMs)
* **API Gateway:** http://localhost:8080
* **Eureka Dashboard:** http://localhost:9000

Nginx serves the built React app and reverse-proxies `/AUTH-SERVICE/**`,
`/POLICY-SERVICE/**`, `/CLAIM-SERVICE/**`, and `/SETTLEMENT-SERVICE/**` directly
to `api-gateway:8080`, so the deployed app works under a single public URL with
no CORS issues.

To run the frontend locally against local Spring Boot services during development:

```bash
cd frontend
npm install
npm run dev
# Opens http://localhost:5173 (Vite proxies /{SERVICE-NAME}/** to http://localhost:8080)
```

## Deploy to Render (free preview)

The root [`render.yaml`](./render.yaml) is a Render Blueprint for all six
backend services, a static React frontend, and a shared Render Postgres
database. Push this repository to GitHub, then in Render choose **New → Blueprint**
and select the repository. Review the resources and choose the Free plan before
applying the Blueprint. The Blueprint generates one `JWT_SECRET` shared by all
JWT/resource services. The frontend URL is supplied to the Vite build from the
gateway URL.

The Blueprint uses each backend's Dockerfile from `backend/`, registers
instances in Eureka using their public HTTPS URLs, and connects to Postgres
using Render-provided host and credential variables. Once deployed, open the
`vanguard-frontend` static-site URL.

Free instances are suitable for demos, not production. Render spins down idle
free web services after 15 minutes; the first request after a spin-down can
take about a minute, and separate free microservices may be asleep when Eureka
tries to route to them. Free web services also share 750 instance-hours per
workspace per month. A free Render Postgres database has a 1 GB limit and
expires 30 days after creation, so back up or migrate the data before then.

## Notes / things to adjust before a real deployment

* The JWT secret is a plain string in `application.properties` for all four
  services (`auth-service`, `policy-service`, `claim-service`, `settlement-service`)
  — for production, pull it from an environment variable or a secrets manager instead.
* Roles used throughout: `POLICYHOLDER`, `ADJUSTER`, `ADMIN`.
* `ddl-auto=update` is convenient for development; swap to a managed
  migration tool (Flyway/Liquibase) before production.
