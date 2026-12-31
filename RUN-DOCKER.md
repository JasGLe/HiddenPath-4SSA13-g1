# Run HiddenPath in Docker (Mac, zsh)

One `docker compose` starts the whole platform from the repo root:

| Container | What | URL on your Mac |
|---|---|---|
| `hiddenpath-postgres-user-reputation` | Postgres 17, database of user-reputation only | `localhost:5434` (DBeaver) |
| `hiddenpath-postgres-guide` | Postgres 17, database of guide-service only | `localhost:5436` (DBeaver) |
| `hiddenpath-guide-service` | Guide calendars: slots and unavailability (no host port) | through the gateway only |
| `hiddenpath_keycloak` | Keycloak (realm `hiddenpath`) | http://localhost:8180 |
| `hiddenpath-rabbitmq` | RabbitMQ | http://localhost:15672 (guest/guest) |
| `hiddenpath-mailpit` | Fake SMTP + inbox | http://localhost:8025 |
| `hiddenpath-mongodb` | MongoDB (notification-service) | `localhost:27017` |
| `hiddenpath-eureka-1`, `hiddenpath-eureka-2` | 2 Eureka servers replicating each other | http://localhost:8761, http://localhost:8762 |
| `hiddenpath-user-reputation-1`, `-2` | 2 replicas of user-reputation (no host port) | through the gateway only |
| `hiddenpath-api-gateway-1`, `-2` | 2 instances of Spring Cloud Gateway, Random LB on user-reputation (no host port) | through `gateway-lb` only |
| `hiddenpath-gateway-lb` | nginx, sends every call to a gateway that is up | http://localhost:8888 |
| `hiddenpath-web` | Angular app on nginx, calls the gateway only | http://localhost:4200 |

All containers are on the `hiddenpath-net` network and each one has a Docker volume
(`docker volume ls | grep hiddenpath`).

Start order (enforced with `depends_on: condition: service_healthy`):
Postgres / RabbitMQ / Keycloak / Mailpit / MongoDB → Eureka 1 + 2 → user-reputation ×2 → gateway ×2 → gateway-lb → web.

---

## 1. One-time setup

```zsh
cd ~/path/to/HiddenPath-4SSA13-g1
cp .env.example .env
open -e .env      # set DB_PASSWORD (same as your local Postgres) and KEYCLOAK_ADMIN_CLIENT_SECRET
```

If the old infra stack is running on its own, stop it first (same container names and ports):

```zsh
docker compose -f infra/docker-compose.yml down
```

Stop your local `./mvnw spring-boot:run` services and `ng serve` too (ports 8761, 8762, 8888, 4200).

> The containers get new volumes (project `hiddenpath`), so Keycloak starts from the realm file again
> (test users `traveler1` / `guide1` / `admin1`, password `pass123`). Set the `user-reputation-admin`
> client secret again in Keycloak (Clients > user-reputation-admin > Credentials > Regenerate) and put it
> in `.env`. Keycloak's data is now kept in the `keycloak_data` volume across restarts.

## 2. Copy your local data into the new Postgres (once)

Your current data is in the Postgres on your Mac (port 5433). The dump is made with the `postgres:17`
image, so you need no Postgres tools installed.

```zsh
source .env
# 1) dump the local database (host.docker.internal = your Mac, seen from a container)
docker run --rm postgres:17 pg_dump \
  "postgresql://hiddenpath:${DB_PASSWORD}@host.docker.internal:5433/user_reputation_db" \
  --no-owner --no-privileges > user_reputation_db.sql

# 2) start ONLY the new database (empty), then restore into it
docker compose up -d postgres-user-reputation
sleep 5
docker compose exec -T postgres-user-reputation \
  psql -q -U hiddenpath -d user_reputation_db -v ON_ERROR_STOP=1 < user_reputation_db.sql

# 3) check
docker compose exec postgres-user-reputation \
  psql -U hiddenpath -d user_reputation_db -c "select count(*) from users;"
```

- If `pg_dump` says "server version mismatch", your local Postgres is newer: use the same major
  version in step 1 (for example `postgres:18`).
- Restore into an **empty** database only. To start again:
  `docker compose down` then `docker volume rm hiddenpath_user_reputation_pgdata`.
- `user_reputation_db.sql` contains your data: don't commit it (delete it after the restore).

## 3. Start everything

```zsh
docker compose up -d --build     # builds the 4 images from the sources (first time: a few minutes)
docker compose ps                # wait until every container is "healthy"
```

After that, `docker compose up -d` without `--build` pulls the images from Docker Hub (section 6).

Wait about 30 seconds after "healthy": the gateway refreshes its routes from Eureka every 30 s,
so the first calls can return 404 until then.

Logs: `docker compose logs -f user-reputation` (both replicas), or the files in the volumes
(`docker run --rm -v hiddenpath_user_reputation_logs:/logs alpine ls /logs`).

## 4. Checks

```zsh
# Eureka: 2 user-reputation instances + the gateway, on both Eureka servers
open http://localhost:8761 http://localhost:8762

# Load balancing: the header says which replica answered (Random load balancer in the gateway)
repeat 10 { curl -s -D - -o /dev/null http://localhost:8888/user-reputation-service/api/users/instance | grep -i x-instance-id }

# JWT checked by the container (token from Keycloak on localhost:8180)
TOKEN=$(curl -s -X POST http://localhost:8180/realms/hiddenpath/protocol/openid-connect/token \
  -d grant_type=password -d client_id=hiddenpath-frontend -d username=traveler1 -d password=pass123 \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)["access_token"])')
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8888/user-reputation-service/api/users/me

# Front end
open http://localhost:4200
```

Postman: run folder **13. Docker: load balancing** (after folders 0 and 1). It checks the 2 instances in
Eureka, sends 20 calls through the gateway and shows how many each replica answered, and checks that
eureka-2 has the same registry.

Failover demo:

```zsh
docker stop hiddenpath-user-reputation-2   # calls keep working on replica 1
docker stop hiddenpath-eureka-1            # registry still served by eureka-2
docker start hiddenpath-user-reputation-2 hiddenpath-eureka-1
```

Right after a stop, the gateway's Eureka cache still lists the stopped replica (up to ~30 s). A GET
sent to it is retried on the other replica (about 2 s slower), so it still succeeds; a POST/PUT/DELETE
gets the fallback below instead (never replayed). After that every call goes to the live replica.

### Second gateway (failover)

The frontend and Postman still call `http://localhost:8888`. That port is now nginx (`gateway-lb`, config in
`infra/nginx/gateway-lb.conf`), which forwards to the 2 gateways:

- All your calls go to the same gateway while it is up (`ip_hash`), so `/actuator/circuitbreakers` always
  shows the same circuit breaker: each gateway has its own state. The other gateway is the backup.
- If the gateway can't be reached, the same request is sent to the other one. A POST that already
  reached a gateway is never sent again.
- A restarted gateway is found again by itself (nginx asks Docker's DNS every 5 s).

The `X-Gateway` response header is the address of the gateway that answered (two addresses = the first one
failed and the second one answered).

```zsh
gw() { curl -s -D - -o /dev/null http://localhost:8888/user-reputation-service/api/users/instance | grep -iE 'HTTP/|x-gateway' }
gw                                          # note the address
docker inspect -f '{{.Name}} {{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' hiddenpath-api-gateway-1 hiddenpath-api-gateway-2
docker stop hiddenpath-api-gateway-2        # the one with that address
gw                                          # still 200, from the other gateway
docker start hiddenpath-api-gateway-2
docker logs --tail 20 hiddenpath-gateway-lb # one line per call: gateway used, status, time
```

Limits: if both gateways are down, calls get 502/504 until one is back. nginx itself has no backup (Docker
restarts it if it crashes). The second gateway uses about 400-500 MB of memory: to run only one, set
`GATEWAY_REPLICAS=1` in `.env`, then `docker compose up -d`.

### Circuit breaker, retry and fallback (gateway 1.2.0)

The gateway route `/user-reputation-service/**` has 3 protections (`Backend/api-gateway/.../application.yaml`):

| | What it does |
|---|---|
| **Retry** | GET only: a replica that can't be reached (connect > 2 s, no answer in 4 s, 502/503/504) is retried **once on the other replica** (`RetryAwareRandomLoadBalancer` skips the one that just failed) |
| **Circuit breaker** `userReputationCircuitBreaker` | over the last 10 calls (min. 5), 50 % failures → **OPEN** for 15 s: answers at once without calling the replicas, then **HALF_OPEN** (3 test calls) → CLOSED or OPEN again. Whole call limited to 10 s |
| **Fallback** `/fallback/user-reputation` | 503 + JSON in French instead of a raw gateway error |

The token is still checked first: without a JWT it's 401, never the fallback. A 500 from the service
itself (a bug, a validation error) is returned as is: only "service unreachable" counts as a failure.

Demo (needs a token, see section 4; it lives 5 minutes):

```zsh
cb() { curl -s http://localhost:8888/actuator/circuitbreakers | python3 -m json.tool | grep -A10 userReputation; }
me() { curl -s -w '  -> HTTP %{http_code} in %{time_total}s\n' -H "Authorization: Bearer $TOKEN" \
         http://localhost:8888/user-reputation-service/api/users/me; }

cb                                          # state CLOSED

# 1) Retry / failover: one replica down, every GET still answers (some ~2 s slower = retried)
docker stop hiddenpath-user-reputation-2
repeat 10 { curl -s -o /dev/null -w '%{http_code} %{time_total}s\n' http://localhost:8888/user-reputation-service/api/users/instance }

# 2) Fallback + circuit breaker: both replicas down
docker stop hiddenpath-user-reputation-1
repeat 8 { me }                             # first calls ~4 s, "reason": "Instance injoignable",
                                            # then instant, "reason": "Circuit ouvert : ..."
cb                                          # state OPEN, failedCalls / notPermittedCalls
curl -s http://localhost:8888/actuator/circuitbreakerevents/userReputationCircuitBreaker | python3 -m json.tool | grep stateTransition

# 3) Recovery
docker start hiddenpath-user-reputation-1 hiddenpath-user-reputation-2
# wait until both are healthy + ~30 s (Eureka cache), then:
repeat 3 { me }                             # 200 (or 404 = no profile yet)
cb                                          # HALF_OPEN -> CLOSED after 3 successful calls
```

Fallback body:

```json
{
  "timestamp": "2026-12-15T13:24:14.24Z",
  "status": 503,
  "error": "Service Unavailable",
  "service": "USER-REPUTATION-SERVICE",
  "message": "Le service réputation est momentanément indisponible. Veuillez réessayer dans quelques instants.",
  "reason": "Instance injoignable",
  "path": "/user-reputation-service/api/users/me"
}
```

`reason`: `Instance injoignable` (stopped replica still in the Eureka cache), `Aucune instance disponible
dans Eureka` (both evicted), `Délai de réponse dépassé` (too slow), `Circuit ouvert : ...` (OPEN).

Postman: folder **15. Docker: circuit breaker + retry**, one request at a time (the docker command to run
first is in each request name).

More replicas: `docker compose up -d --scale user-reputation=3`.

## 5. Stop / clean

```zsh
docker compose stop            # stop, keep containers and data
docker compose down            # remove containers, keep volumes (data)
docker compose down -v         # remove containers AND volumes (all data, Keycloak users included)
```

## 6. Push the images to Docker Hub (account `jasserr`)

Your Mac is an M1 (arm64) and the teacher's PC is probably amd64, so the images are pushed for both.
The Maven / npm build runs natively on your Mac (`--platform=$BUILDPLATFORM` in the Dockerfiles); only
the small runtime layer is made per platform, so the amd64 build stays fast.

```zsh
docker login -u jasserr
docker buildx create --name hiddenpath     # once: the multi-platform builder

TAG=1.0.0
# --builder hiddenpath: the default builder (desktop-linux) can't build for 2 platforms,
# and Docker Desktop often switches back to it, so the function names the builder itself.
push() { docker buildx build --builder hiddenpath --platform linux/amd64,linux/arm64 -t "jasserr/${1}:${TAG}" -t "jasserr/${1}:latest" --push "$2"; }
push hiddenpath-user-reputation Backend/user-reputation-service
push hiddenpath-eureka-server   Backend/eureka-server
push hiddenpath-api-gateway     Backend/api-gateway
push hiddenpath-web             Frontend/hiddenpath-web
```

Check on https://hub.docker.com/u/jasserr (4 repositories, tags `1.0.0` and `latest`, 2 platforms each).
Then, on any machine with the repo: `docker compose pull && docker compose up -d`.

The Docker Hub repositories are created by the first push (public by default on a free account).

### After a code change: push a new version

Push only the images whose code changed, under a new tag, then point the compose at it.
Example after the Keycloak security change (user-reputation + api-gateway):

```zsh
TAG=1.1.0
push hiddenpath-user-reputation Backend/user-reputation-service
push hiddenpath-api-gateway     Backend/api-gateway
```

Then in `.env`:

```
USER_REPUTATION_TAG=1.1.0
GATEWAY_TAG=1.1.0
```

and `docker compose up -d` (Eureka and web stay on `TAG=1.0.0`).

Circuit breaker on the user-reputation route (only api-gateway changed): `TAG=1.2.0`,
`push hiddenpath-api-gateway Backend/api-gateway`, then `GATEWAY_TAG=1.2.0` in `.env` and
`docker compose up -d api-gateway`.

Never reuse a tag for different code:
`1.0.0` must stay what it was, only `latest` moves.

### The builder container

`buildx_buildkit_hiddenpath0` (in Docker Desktop's container list) is the `hiddenpath` builder. It is not
part of the app: stop it when you're not pushing (`docker stop buildx_buildkit_hiddenpath0`) to free memory.
The next `push` starts it again by itself. Its download cache stays.

## 7. What changed in the code for Docker

- `application-docker.properties` (user-reputation, eureka-server) and `application-docker.yaml`
  (api-gateway): Spring profile `docker`, enabled by the images. Container names instead of
  `localhost`, Eureka registration with the container hostname instead of `127.0.0.1`, unique
  instance id per replica. Your local runs don't use these files.
- JWT in the container: keys fetched from `http://keycloak:8080/.../certs`, the token issuer stays
  `http://localhost:8180/realms/hiddenpath` (the URL the browser uses).
- user-reputation: `X-Instance-Id` response header and `/api/users/instance` now return the
  instance id (container) instead of only the port.
- `infra/docker-compose.yml`: `hiddenpath-net` network, volumes for Keycloak and Mailpit.
