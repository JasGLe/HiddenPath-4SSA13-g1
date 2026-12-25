#!/usr/bin/env bash
# End-to-end demo of experience-service + notification-service, ONLY through the api-gateway (8888).
#
# Prerequisites: docker compose up -d (whole platform), jq and curl.
# Accounts of infra/keycloak/import/hiddenpath-realm.json (client hiddenpath-frontend, public,
# direct access grants): guide1 / admin1 / traveler1, password pass123.
# The realm has a single guide: "guide2" (guide B) is created at runtime with the Keycloak admin
# REST API (bootstrap admin of infra/docker-compose.yml, KEYCLOAK_ADMIN / KEYCLOAK_ADMIN_PASSWORD).
# No file of infra/ is modified.
#
#   ./scripts/demo-experience-notification.sh            # everything
#   SKIP_FAILOVER=true ./scripts/demo-experience-notification.sh
set -uo pipefail

GW="${GATEWAY_URL:-http://localhost:8888}"
KC="${KEYCLOAK_URL:-http://localhost:8180}"
REALM=hiddenpath
CLIENT=hiddenpath-frontend
PASS="${DEMO_PASSWORD:-pass123}"
EXP="$GW/experience-service/api"
NOTIF="$GW/notification-service/api/notifications"
OK=0; KO=0

command -v jq >/dev/null || { echo "jq is required"; exit 1; }

step()  { printf '\n\033[1;34m== %s\033[0m\n' "$*"; }
pass()  { printf '  \033[32mOK\033[0m  %s\n' "$*"; OK=$((OK+1)); }
fail()  { printf '  \033[31mKO\033[0m  %s\n' "$*"; KO=$((KO+1)); }
expect(){ # expect <label> <expected status> <actual status>
  if [[ "$3" == "$2" ]]; then pass "$1 -> $3"; else fail "$1 -> expected $2, got $3"; fi
}

token() { # token <username>
  curl -s -X POST "$KC/realms/$REALM/protocol/openid-connect/token" \
    -d grant_type=password -d client_id=$CLIENT -d username="$1" -d password="$PASS" | jq -r '.access_token // empty'
}

ensure_guide_b() {
  local admin_token
  admin_token=$(curl -s -X POST "$KC/realms/master/protocol/openid-connect/token" \
    -d grant_type=password -d client_id=admin-cli \
    -d username="${KEYCLOAK_ADMIN:-admin}" -d password="${KEYCLOAK_ADMIN_PASSWORD:-admin}" | jq -r '.access_token // empty')
  [[ -z "$admin_token" ]] && { echo "  cannot log in to the Keycloak admin API"; return 1; }
  local auth=(-H "Authorization: Bearer $admin_token" -H "Content-Type: application/json")
  local id
  id=$(curl -s "${auth[@]}" "$KC/admin/realms/$REALM/users?username=guide2&exact=true" | jq -r '.[0].id // empty')
  if [[ -z "$id" ]]; then
    curl -s -o /dev/null "${auth[@]}" -X POST "$KC/admin/realms/$REALM/users" -d "{\"username\":\"guide2\",\"enabled\":true,
      \"email\":\"guide2@hiddenpath.local\",\"emailVerified\":true,\"firstName\":\"Guide\",\"lastName\":\"B\",
      \"credentials\":[{\"type\":\"password\",\"value\":\"$PASS\",\"temporary\":false}]}"
    id=$(curl -s "${auth[@]}" "$KC/admin/realms/$REALM/users?username=guide2&exact=true" | jq -r '.[0].id')
    local role
    role=$(curl -s "${auth[@]}" "$KC/admin/realms/$REALM/roles/guide")
    curl -s -o /dev/null "${auth[@]}" -X POST "$KC/admin/realms/$REALM/users/$id/role-mappings/realm" -d "[$role]"
    echo "  guide2 created (role guide)"
  fi
}

jwt_claim() { # jwt_claim <token> <claim>  (base64url payload, padding restored)
  local p; p=$(cut -d. -f2 <<<"$1" | tr '_-' '/+'); while (( ${#p} % 4 )); do p+="="; done
  base64 -d <<<"$p" 2>/dev/null | jq -r ".$2"
}

status_of() { curl -s -o /dev/null -w '%{http_code}' "$@"; }

step "1. Keycloak tokens (password grant on $CLIENT)"
ensure_guide_b
GUIDE_A=$(token guide1); GUIDE_B=$(token guide2); ADMIN=$(token admin1); TRAVELER=$(token traveler1)
for v in GUIDE_A GUIDE_B ADMIN TRAVELER; do [[ -n "${!v}" ]] && pass "token $v" || fail "token $v"; done
GUIDE_A_ID=$(jwt_claim "$GUIDE_A" sub)
echo "  guide A sub = $GUIDE_A_ID ; iss = $(jwt_claim "$GUIDE_A" iss)"

step "2. Category (admin) + experience created by guide A (guideId taken from the JWT)"
CAT=$(curl -s -H "Authorization: Bearer $ADMIN" "$EXP/categories" | jq -r '.[0].id // empty')
if [[ -z "$CAT" ]]; then
  CAT=$(curl -s -X POST -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
    -d '{"name":"Nature"}' "$EXP/categories" | jq -r '.id')
fi
BODY=$(jq -n --arg c "$CAT" '{guideId:"00000000-0000-0000-0000-000000000000", title:"Kayak a Tabarka (demo)",
  description:"Sortie en kayak le long de la cote corallienne, encadree par un guide local.",
  price:45, durationMinutes:120, maxParticipants:8, city:"Tabarka", categoryId:$c}')
CREATED=$(curl -s -X POST -H "Authorization: Bearer $GUIDE_A" -H 'Content-Type: application/json' -d "$BODY" "$EXP/experiences")
EXP_ID=$(jq -r '.id // empty' <<<"$CREATED")
[[ -n "$EXP_ID" ]] && pass "created $EXP_ID (status $(jq -r .status <<<"$CREATED"))" || fail "create: $CREATED"
[[ "$(jq -r .guideId <<<"$CREATED")" == "$GUIDE_A_ID" ]] && pass "guideId = sub of guide A (body value ignored)" || fail "guideId not from JWT"

step "3. Image + submit (sync: user-reputation-service) -> automatic validation (async, RabbitMQ)"
expect "POST image" 201 "$(status_of -X POST -H "Authorization: Bearer $GUIDE_A" -H 'Content-Type: application/json' \
  -d '{"url":"https://images.unsplash.com/photo-1500530855697-b586d89ba3ee","cover":true}' "$EXP/experiences/$EXP_ID/images")"
SUBMIT=$(curl -s -X POST -H "Authorization: Bearer $GUIDE_A" -H 'X-Correlation-Id: demo-'"$EXP_ID" "$EXP/experiences/$EXP_ID/submit")
echo "  submit: $SUBMIT"
for i in $(seq 1 15); do
  ST=$(curl -s -H "Authorization: Bearer $GUIDE_A" "$EXP/experiences/$EXP_ID" | jq -r .status)
  [[ "$ST" != "PENDING_REVIEW" ]] && break; sleep 1
done
[[ "$ST" == "PUBLISHED" ]] && pass "validated automatically -> PUBLISHED" || fail "status after validation: $ST"

step "4. Notification visible for guide A only (experience.published.v1 -> notification-service)"
for i in $(seq 1 10); do
  N=$(curl -s -H "Authorization: Bearer $GUIDE_A" "$NOTIF/mine?type=EXPERIENCE_PUBLISHED&size=50" \
      | jq --arg e "$EXP_ID" '[.items[] | select(.referenceId == $e)] | length')
  [[ "$N" -ge 1 ]] && break; sleep 1
done
[[ "${N:-0}" -ge 1 ]] && pass "guide A has the EXPERIENCE_PUBLISHED notification" || fail "no notification for guide A"
NB=$(curl -s -H "Authorization: Bearer $GUIDE_B" "$NOTIF/mine?size=100" | jq --arg e "$EXP_ID" '[.items[] | select(.referenceId == $e)] | length')
[[ "$NB" == "0" ]] && pass "guide B does not see it" || fail "guide B sees $NB notification(s)"
echo "  unread count guide A: $(curl -s -H "Authorization: Bearer $GUIDE_A" "$NOTIF/unread-count")"
echo "  guide activity (2 MS): $(curl -s -H "Authorization: Bearer $GUIDE_A" "$NOTIF/guide-activity/$GUIDE_A_ID")"

step "5. Rights"
expect "no token -> GET experiences" 401 "$(status_of "$EXP/experiences")"
expect "no token -> GET notifications/mine" 401 "$(status_of "$NOTIF/mine")"
expect "guide B updates A's experience" 403 "$(status_of -X PUT -H "Authorization: Bearer $GUIDE_B" -H 'Content-Type: application/json' -d "$BODY" "$EXP/experiences/$EXP_ID")"
expect "guide B deletes A's experience" 403 "$(status_of -X DELETE -H "Authorization: Bearer $GUIDE_B" "$EXP/experiences/$EXP_ID")"
expect "traveler creates an experience" 403 "$(status_of -X POST -H "Authorization: Bearer $TRAVELER" -H 'Content-Type: application/json' -d "$BODY" "$EXP/experiences")"
expect "guide posts a notification (admin only)" 403 "$(status_of -X POST -H "Authorization: Bearer $GUIDE_A" -H 'Content-Type: application/json' \
  -d "{\"userId\":\"$GUIDE_A_ID\",\"type\":\"MANUAL\",\"title\":\"t\",\"message\":\"m\"}" "$NOTIF")"
expect "traveler reads published experience" 200 "$(status_of -H "Authorization: Bearer $TRAVELER" "$EXP/experiences/$EXP_ID")"

step "6. Load balancing: GET /experiences/instance x10"
for i in $(seq 1 10); do curl -s "$EXP/experiences/instance"; echo; done | sort | uniq -c

if [[ "${SKIP_FAILOVER:-false}" != "true" ]]; then
  step "7. Stop one experience-service instance, calls keep working"
  ONE=$(docker ps --filter "label=com.docker.compose.service=experience-service" --format '{{.Names}}' | head -1)
  docker stop "$ONE" >/dev/null && echo "  stopped $ONE"
  sleep 5
  for i in $(seq 1 6); do printf '  %s  ' "$(status_of -H "Authorization: Bearer $TRAVELER" "$EXP/experiences?size=1")"; curl -s "$EXP/experiences/instance"; echo; done

  step "8. Stop every instance: gateway circuit breaker fallback"
  ALL=$(docker ps --filter "label=com.docker.compose.service=experience-service" --format '{{.Names}}')
  [[ -n "$ALL" ]] && docker stop $ALL >/dev/null
  sleep 3
  curl -s -H "Authorization: Bearer $TRAVELER" "$EXP/experiences?size=1"; echo
  echo "  restarting..."; docker compose up -d experience-service >/dev/null 2>&1 || docker start "$ONE" $ALL >/dev/null
fi

printf '\n\033[1m%d OK, %d KO\033[0m\n' "$OK" "$KO"
[[ "$KO" -eq 0 ]]
