# Security with Keycloak: how it works and how to test it

## Where each homework step is

| Step | Where |
|---|---|
| Keycloak container + start order | `infra/docker-compose.yml` (healthcheck); `user-reputation` and `api-gateway` wait for `keycloak: service_healthy` in `docker-compose.yml` |
| Realm by script | `infra/keycloak/import/hiddenpath-realm.json` (imported at startup with `--import-realm`) |
| Services: pom + properties | `spring-boot-starter-security-oauth2-resource-server` + `spring.security.oauth2.resourceserver.jwt.*` in user-reputation and api-gateway |
| Config classes | `user-reputation-service/.../config/SecurityConfig.java` (servlet), `api-gateway/.../config/SecurityConfig.java` (WebFlux) |
| Keycloak roles → Spring roles | `jwtAuthenticationConverter()` in user-reputation's `SecurityConfig`: `realm_access.roles` → `ROLE_admin`, `ROLE_guide`, `ROLE_traveler` |
| Token in async calls (RabbitMQ) | `user-reputation-service/.../security/` (`AmqpSecurityConfig`, `RabbitListenerSecurityAdvice`) + outbox (`authToken` column) + `FeignConfig` |
| `iss` claim | `KC_HOSTNAME` in `infra/docker-compose.yml` |
| Get a token, test the rights | this file + Postman folder **14. Security** |

## How it works

- **Gateway = single locked door.** Every route needs a valid token (all pages of the app need a login).
  Public: CORS preflight, `/actuator/**`, Swagger, `/fallback/**`, the load-balancing demo endpoint.
  The gateway forwards the token, and each service checks the roles itself.
- **`iss` claim.** Keycloak has one fixed public URL (`KC_HOSTNAME=http://localhost:8180`), so every token has
  `iss = http://localhost:8180/realms/hiddenpath`, whether it was requested from the Mac (`localhost:8180`)
  or from a container (`keycloak:8080`). Services compare `iss` with that value and download the signing
  keys from `keycloak:8080` (`jwk-set-uri`), because a container can't reach `localhost:8180`.
- **Token in async calls.**
  1. Publisher: every RabbitMQ message sent during a user request gets an `Authorization: Bearer <jwt>` header.
     Domain events go through the outbox: the token is stored with the row, sent as header, then erased.
  2. Consumer: before each `@RabbitListener` call, the token of the header is checked (signature, expiry, iss)
     and put in the security context, so the Feign calls of the listener carry it (`FeignConfig`).
  3. No token or expired token (a message retried after 5 min): the listener uses the service's own Keycloak
     account (`user-reputation-admin`, client credentials).

## Test with curl (zsh)

```zsh
kc_token() {
  curl -s http://localhost:8180/realms/hiddenpath/protocol/openid-connect/token \
    -d grant_type=password -d client_id=hiddenpath-frontend -d username=$1 -d password=pass123 \
    | python3 -c 'import sys,json; print(json.load(sys.stdin)["access_token"])'
}
jwt_claims() { python3 -c 'import sys,json,base64; p=sys.argv[1].split(".")[1]; print(json.dumps(json.loads(base64.urlsafe_b64decode(p+"="*(-len(p)%4))), indent=1))' $1 }

TRAVELER=$(kc_token traveler1)
ADMIN=$(kc_token admin1)
jwt_claims $TRAVELER | grep -A6 '"iss"\|realm_access'   # iss + roles

GW=http://localhost:8888/user-reputation-service
curl -s -o /dev/null -w '%{http_code}\n' $GW/api/users/me                                         # 401 no token
curl -s -o /dev/null -w '%{http_code}\n' -H 'Authorization: Bearer abc.def.ghi' $GW/api/users/me  # 401 forged
curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $TRAVELER" "$GW/api/users?size=1"   # 403 traveler, admin endpoint
curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $ADMIN"    "$GW/api/users?size=1"   # 200 admin
```

| Call | Expected |
|---|---|
| No token | 401 |
| Forged / expired token | 401 |
| Traveler on own data | 200 / 201 |
| Traveler on an admin endpoint | 403 |
| Admin on an admin endpoint | 200 |

## Check the async propagation

```zsh
docker compose logs -f user-reputation | grep 'security context'
```

Then create a profile or a review in the app (or run Postman folder 14, requests 8 and 9). Expected lines:

```
[user-reputation.mail] security context restored from the message: user token of traveler1
[user-reputation.review-events] user token in the message rejected (...), falling back to the service account
[user-reputation.review-events] no valid user token in the message: security context set with the service account (service-account-user-reputation-admin)
```
