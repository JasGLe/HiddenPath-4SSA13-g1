# Run HiddenPath in Docker (Mac, zsh)

One `docker compose` starts the whole platform from the repo root:

| Container | What | URL on your Mac |
|---|---|---|
| `hiddenpath-postgres-user-reputation` | Postgres 17, database of user-reputation only | `localhost:5434` (DBeaver) |
| `hiddenpath_keycloak` | Keycloak (realm `hiddenpath`) | http://localhost:8180 |
| `hiddenpath-rabbitmq` | RabbitMQ | http://localhost:15672 (guest/guest) |
| `hiddenpath-mailpit` | Fake SMTP + inbox | http://localhost:8025 |
| `hiddenpath-mongodb` | MongoDB (notification-service) | `localhost:27017` |
| `hiddenpath-eureka-1`, `hiddenpath-eureka-2` | 2 Eureka servers replicating each other | http://localhost:8761, http://localhost:8762 |
| `hiddenpath-user-reputation-1`, `-2` | 2 replicas of user-reputation (no host port) | through the gateway only |
| `hiddenpath-api-gateway` | Spring Cloud Gateway, Random LB on user-reputation | http://localhost:8888 |
| `hiddenpath-web` | Angular app on nginx, calls the gateway only | http://localhost:4200 |

All containers are on the `hiddenpath-net` network and each one has a Docker volume
(`docker volume ls | grep hiddenpath`).

Start order (enforced with `depends_on: condition: service_healthy`):
Postgres / RabbitMQ / Keycloak / Mailpit / MongoDB → Eureka 1 + 2 → user-reputation ×2 → gateway → web.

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

Right after a stop, a call or two can fail (500) until the gateway's Eureka cache drops the stopped
instance (up to ~30 s). After that every call succeeds.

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

and `docker compose up -d` (Eureka and web stay on `TAG=1.0.0`). Never reuse a tag for different code:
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
