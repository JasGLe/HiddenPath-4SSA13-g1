# HORS_PERIMETRE

Changements jugés utiles mais **non effectués** car ils touchent des zones interdites (api-gateway, eureka-server, guide-service, booking-service, itinerary-service, user-reputation-service, infra/).

| # | Zone | Constat | Changement suggéré |
|---|---|---|---|
| 1 | infra/ (realm Keycloak) | Le realm importé ne contient qu'un guide (`guide1`) ; le test « guide B → 403 » nécessite un second guide. | Ajouter `guide2` (rôle `guide`) au realm. En attendant, `scripts/demo-experience-notification.sh` le crée via l'API admin Keycloak. |
| 2 | api-gateway | La route experience-service n'a ni connect-timeout ni filtre Retry (contrairement à user-reputation-service) : bascule plus lente si une instance tombe. | Aligner la route experience sur celle de user-reputation. |
| 3 | api-gateway | Pas de route explicite pour notification-service : l'accès passe par le discovery locator `/notification-service/**`. | Ajouter une route `/api/notifications/**` → `lb://notification-service`. |
| 4 | api-gateway (docker-compose) | Le bloc `api-gateway` ne dépend pas de `notification-service`. | Ajouter `notification-service: condition: service_healthy` dans son `depends_on`. |
| 5 | booking-service | La queue `booking.experience-status.queue` déclarée par experience-service n'a pas de consommateur ; booking-service consomme `booking-service.experience-events`. | Faire consommer l'une ou l'autre de façon cohérente côté booking (aucun nom modifié ici pour ne pas casser le contrat). |
| 6 | .env.example racine | Absence de `NOTIFICATION_REPLICAS`, `DOCKERHUB_USER`, `TAG`. | Les ajouter (des valeurs par défaut sont prévues dans le compose). |
| 7 | docker-compose.yml (hors blocs autorisés) | Le volume `notification_logs` a dû être ajouté dans la section `volumes:` de premier niveau. | À valider par l'équipe (seule ligne hors des trois blocs). |