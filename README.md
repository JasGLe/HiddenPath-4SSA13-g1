<div align="center">

#  HiddenPath

### *Explore Beyond the Ordinary*

**Découvrez des expériences locales authentiques, au-delà des circuits touristiques classiques.**

`Angular` · `Spring Boot` · `Spring Cloud` · `.NET` · `Keycloak` · `RabbitMQ` · `PostgreSQL` · `MongoDB`

</div>

---

##  À propos

**HiddenPath** est une plateforme web de tourisme alternatif qui met en relation des voyageurs avec des guides et des hôtes locaux. Elle valorise des expériences authentiques : découvertes culturelles, randonnées, ateliers artisanaux et activités gastronomiques.

Le projet est réalisé dans un cadre académique à l'aide d'**Angular** et de **Spring Boot / .NET**, avec une organisation en **six microservices** orchestrés par un **API Gateway** et un **Service Discovery (Eureka)**.

##  Fonctionnalités principales

- Découvrir et rechercher des expériences touristiques locales.
- Consulter les profils des guides et leurs disponibilités.
- Réserver des activités et suivre ses réservations.
- Créer des itinéraires personnalisés selon ses préférences et son budget.
- Publier des avis et consulter la réputation des guides.
- Recevoir des notifications liées aux activités et aux réservations.

##  Utilisateurs

- **Voyageur** : découvre, réserve et évalue des expériences ; organise ses itinéraires.
- **Guide local** : présente ses prestations, publie des expériences et gère ses disponibilités.
- **Administrateur** : supervise les utilisateurs et modère les contenus.

##  Architecture

```
                        ┌──────────────────┐
                        │   API Gateway    │
                        │    (port 8888)   │
                        └────────┬─────────┘
                                 │
                     ┌───────────┼───────────┐
                     │    Eureka Discovery   │
                     │  (peer1:8761/peer2:8762)│
                     └───────────┬───────────┘
                                 │
        ┌────────┬───────┬───────┼───────┬──────────┬──────────┐
        │        │       │       │       │          │          │
   Experience  Guide  Booking Itinerary User &   Notification
    :8080     :8082   :8084   :8085    Reputation  :8099
                                        :8083
```

##  Microservices

| Service | Port | Technologie | Base de données | API Base Path |
|---|---|---|---|---|
| **API Gateway** | 8888 | Spring Boot (WebFlux) | — | Agrège tous les services |
| **Eureka Server** | 8761 / 8762 | Spring Boot | — (registre en mémoire) | — |
| **Experience Management** | 8080 | Spring Boot | PostgreSQL (`experience_db`) | `/api/experiences`, `/api/categories` |
| **Guide & Availability** | 8082 | Spring Boot | PostgreSQL (`guide_db`) | `/api/v1/guides`, `/api/v1/guides/{id}/availability` |
| **User & Reputation** | 8083 | Spring Boot | PostgreSQL (`user_reputation_db`) | `/api/users`, `/api/reviews`, `/api/reports` |
| **Booking Management** | 8084 | Spring Boot | PostgreSQL (`booking_db`) | `/api/v1/bookings` |
| **Smart Itinerary** | 8085 | Spring Boot | PostgreSQL (`itinerary_db`) | `/api/v1/itineraries` |
| **Notification Management** | 8099 | .NET 10 (ASP.NET Core) | MongoDB (`notification_db`) | — |

##  Composants transversaux

### API Gateway
- **Routage dynamique** via Eureka Service Discovery
- **Circuit Breaker** (Resilience4j) avec fallback pour le service Experience
- **Load Balancing** personnalisé : Random pour User & Reputation, Weighted pour Experience
- **Swagger UI centralisé** agrégeant la documentation OpenAPI de tous les services (`/swagger-ui.html`)

### Service Discovery (Eureka)
- Architecture **haute disponibilité** avec deux peers répliqués (8761 / 8762)
- Découverte automatique des services et health checks

### Sécurité
- **Keycloak** (OAuth2 / JWT) pour l'authentification des services Booking et User & Reputation
- Issuer URI : `http://localhost:8180/realms/hiddenpath`

### Communication inter-services
- **RabbitMQ** pour la messagerie asynchrone (User & Reputation, Booking)
- **OpenFeign** pour les appels synchrones entre services

### Documentation API
- **SpringDoc OpenAPI** intégré à chaque service Java
- **Swagger/Swashbuckle** pour le service Notification (.NET)
- Accès centralisé via le Gateway : `http://localhost:8888/swagger-ui.html`

## Experience Service & Notification Service

> Équipe (auteurs du dépôt) : **Safa Jelassi** (experience-service, notification-service, front Experience), Jasser Yahyaoui, Mohamed Aziz Heni, Mohamed Aziz Belarbi, Mohamed Nassim Kerkeni.

### Rôle

- **experience-service** (Spring Boot 4.1, Java 17, PostgreSQL `postgres-experience`) : catalogue des expériences proposées par les guides (CRUD, images, catégories), cycle de vie `DRAFT → PENDING_REVIEW → PUBLISHED/REJECTED → ARCHIVED`, validation asynchrone, appels synchrones résilients (Resilience4j) vers `guide-service` et `user-reputation-service`.
- **notification-service** (.NET 10, MongoDB) : notifications utilisateur alimentées par RabbitMQ (événements `experience.*` et `notification.*`), rappels périodiques des expériences rejetées, agrégation « activité du guide » (user-reputation + experience).

Les deux services s'enregistrent sur les **deux Eureka** (`eureka-1:8761`, `eureka-2:8762`), tournent en **2 instances** (`deploy.replicas`) et sont exposés par la gateway (`http://localhost:8888/<service-name>/...`). Jeton Keycloak obligatoire (realm `hiddenpath`, vérification de l'`iss`).

### Endpoints experience-service

| Méthode | Route | Rôle | Codes |
|---|---|---|---|
| GET | `/api/experiences` (filtres, paginé) | authentifié (non-admin/non-propriétaire : PUBLISHED forcé) | 200, 401 |
| GET | `/api/experiences/{id}` | authentifié (non publiée → 404 sauf propriétaire/admin) | 200, 401, 404 |
| GET | `/api/experiences/mine` | guide, admin (ses propres expériences) | 200, 401, 403 |
| POST | `/api/experiences` | guide, admin (`guideId` = `sub` du jeton, jamais le corps) | 201, 400, 401, 403 |
| PUT | `/api/experiences/{id}` | propriétaire, admin | 200, 400, 401, 403, 404, 409 |
| DELETE | `/api/experiences/{id}` | propriétaire, admin (publiée → archivée) | 204, 401, 403, 404, 409 |
| POST | `/api/experiences/{id}/submit` | propriétaire, admin (2 MS : user-reputation, et guide-service pour le profil du calendrier relié à l'expérience, ou `guideProfileId` à défaut) | 200, 401, 403, 404, 409, 422, 503 |
| POST/PUT/DELETE | `/api/experiences/{id}/images[/{imageId}]` | propriétaire, admin | 201/200/204, 400, 401, 403, 404, 409 |
| POST | `/api/experiences/{id}/images/upload?cover=` (multipart, champ `file`) | propriétaire, admin | 201, 400, 401, 403, 404, 409, 413 |
| GET | `/api/experiences/{id}/guide-reputation` | authentifié (1 MS) | 200, 401, 404, 503 |
| PUT | `/api/experiences/{id}/publish`, `/{id}/reject` | admin | 200, 400, 401, 403, 404, 409 |
| GET | `/api/experiences/guide-profiles` | guide, admin (profils de guide-service à choisir dans une liste, 1 MS) | 200, 401, 403, 503 |
| PUT | `/api/experiences/{id}/guide-profile` | propriétaire, admin (relie le calendrier du guide ; `null` pour le retirer) | 200, 400, 401, 403, 404, 503 |
| GET | `/api/experiences/{id}/guide-availability` | authentifié (guide-service ; dates seulement, le calendrier est celui relié par le guide) | 200, 400, 401, 404, 409, 503 |
| GET | `/api/experiences/{id}/booking-readiness` | authentifié (2 MS : guide + user-reputation ; dates seulement) | 200, 400, 401, 404, 409, 503 |
| GET | `/api/experiences/{id}/overview` | traveler, guide, admin (2 MS appelés en parallèle : guide + user-reputation ; réponse partielle `degraded=true` si l'un est en panne) | 200, 400, 401, 403, 404 |
| POST | `/api/experiences/{id}/validate-preview` | propriétaire, admin (exécute les règles de modération sans soumettre) | 200, 401, 403, 404 |
| GET | `/api/experiences/{id}/validation-report` | propriétaire, admin (dernier rapport de modération) | 200, 401, 403, 404 |
| GET | `/api/experiences/{id}/timeline` | propriétaire, admin (historique des changements de statut) | 200, 401, 403, 404 |
| GET | `/api/experiences/{id}/quality-score` | propriétaire, admin (score sur 100 avec conseils, 1 MS : user-reputation) | 200, 401, 403, 404 |
| GET | `/api/experiences/{id}/price-suggestion` | propriétaire, admin (prix conseillé et son explication, 1 MS : user-reputation) | 200, 401, 403, 404 |
| GET | `/api/experiences/outbox/stats` | admin (événements en attente, envoyés, en échec) | 200, 401, 403 |
| POST | `/api/experiences/outbox/retry-failed` | admin (relance des événements en échec) | 200, 401, 403 |
| GET | `/api/experiences/trace/{correlationId}` | admin (chaîne complète d'une requête : HTTP, outbox, RabbitMQ) | 200, 400, 401, 403, 404 |
| GET | `/api/experiences/resilience/state` | admin (état des disjoncteurs et des pannes simulées) | 200, 401, 403 |
| POST / DELETE | `/api/experiences/chaos` | admin (injecte ou retire une panne simulée ; 409 sans `CHAOS_ENABLED=true`) | 200/204, 400, 401, 403, 409 |
| GET | `/api/experiences/instance` | public (montre l'instance qui répond) | 200 |
| GET/POST/PUT/DELETE | `/api/categories` | lecture authentifiée, écriture admin | 200/201/204, 401, 403 |
| GET | `/actuator/health`, `/actuator/info` | public | 200 |
| GET | `/actuator/metrics`, `/actuator/prometheus` | admin | 200, 401, 403 |

Swagger : `http://localhost:8888/swagger-ui.html` (gateway, schéma Bearer) ; description OpenAPI du service : `/v3/api-docs`.

Photos : le front envoie la photo choisie sur l'ordinateur (JPG, PNG ou WebP, 5 Mo maximum, redimensionnée à 1600 px) en multipart sur `/images/upload`. Le type réel est lu dans les premiers octets du fichier (un GIF renommé en `.png` est refusé). La route JSON `POST /images` (champ `url` en data URL) reste disponible. La photo est stockée dans la colonne texte `content` et renvoyée en data URL dans `url` et `coverImageUrl`. Règles : autre format → 400 ; plus de 5 Mo → 413 ; photos d'une expérience PENDING_REVIEW ou ARCHIVED → 409 ; suppression de la dernière photo d'une expérience PUBLISHED → 409. Pagination (`/api/experiences`, `/mine`) : `content`, `totalElements`, `totalPages`, `number`, `size`. Un guide qui n'a pas encore de profil dans user-reputation-service (404) peut soumettre : il est traité comme un guide sans avis.

### Endpoints notification-service

| Méthode | Route | Rôle | Codes |
|---|---|---|---|
| GET | `/api/notifications?userId` | authentifié (admin : tout ; sinon ses notifications) | 200, 401, 403 |
| GET | `/api/notifications/mine?page&size` | authentifié | 200, 401 |
| GET | `/api/notifications/unread-count` | authentifié | 200, 401 |
| GET | `/api/notifications/{id}` | propriétaire, admin | 200, 401, 403, 404 |
| PATCH | `/api/notifications/{id}/read` | propriétaire, admin | 200, 400, 401, 403, 404 |
| POST | `/api/notifications/read-all` | authentifié (ses notifications) | 200, 401 |
| POST | `/api/notifications` | admin | 201, 400, 401, 403 |
| PUT / DELETE | `/api/notifications/{id}` | propriétaire, admin | 200/204, 401, 403, 404 |
| POST | `/api/notifications/reputation-digest/{userId}` | l'utilisateur lui-même, admin (1 MS) | 201, 401, 403, 404, 409, 503 |
| GET | `/api/notifications/guide-activity/{guideId}` | guide lui-même, admin (2 MS) | 200, 401, 403, 503 |
| POST | `/api/notifications/reminders/run` | admin | 200, 401, 403 |
| GET | `/api/notifications/stream?lang` | authentifié (notifications en temps réel, Server-Sent Events ; `lang` inconnu → 400) | 200, 400, 401 |
| GET / PUT | `/api/notifications/preferences` | authentifié (langue de lecture `fr`/`en`, types en sourdine) | 200, 400, 401 |
| GET | `/api/notifications/admin/stats` | admin (volumes par type, état du réplica) | 200, 401, 403 |
| GET | `/health`, `/health/live`, `/health/ready`, `/info` | public | 200, 503 |
| GET | `/metrics` (Prometheus) | admin | 200, 401, 403 |

Swagger : `/swagger` (schéma Bearer).

### Événements RabbitMQ

| Exchange | Routing key | Queue | Producteur → Consommateur |
|---|---|---|---|
| `hiddenpath.events` (topic) | `experience.submitted.v1` | `experience.validation.queue` (DLQ `.dlq` via `hiddenpath.events.dlx`) | experience → experience (validation async) |
| `hiddenpath.events` | `guide.suspended.v1` | `experience.guide-suspended.queue` (DLQ `.dlq`) | user-reputation → experience (dépublication) |
| `hiddenpath.events` | `review.created.v1` | `experience.reviews.queue` | user-reputation → experience |
| `hiddenpath.events` | `experience.published/unpublished/deleted.v1` | `booking-service.experience-events` (déclarée par booking) | experience → booking |
| `hiddenpath.events` | `experience.#` | `notification-service.experience-events` (DLQ `.dlq`) | experience → notification |
| `hiddenpath.notifications` (topic) | `notification.#` | `notification-service.notifications` (DLQ `.dlq`) | user-reputation → notification |
| `hiddenpath.events` | `booking.confirmed/cancelled/completed.v1` | `experience-service.booking-events` (DLQ `.dlq`) | booking → experience (compteurs de popularité) |
| `notification-service.realtime` (fanout) | (aucune) | `notification-service.realtime.<id du réplica>` (exclusive, auto-supprimée) | notification → tous les réplicas notification (diffusion temps réel) |

Messages : JSON avec `eventId` (idempotence), `type`, `occurredAt`, `payload`, en-tête `X-Correlation-Id`. Aucun JWT dans les messages publiés par experience-service (l'acteur est transmis via `actorId`/`actorUsername`).

Fiabilité : experience-service enregistre chaque événement dans une table outbox dans la même transaction que le changement, puis un relais l'envoie à RabbitMQ ; si le broker est arrêté, les événements attendent et partent à son retour. `experience.rejected.v1` porte le détail des règles violées (`violations`, `blockingCount`, `warningCount`), que notification-service affiche dans la notification de rejet, en français ou en anglais. `review.created.v1` met à jour la note moyenne de l'expérience (DLQ `experience.reviews.queue.dlq`).

### Variables d'environnement

| Service | Variable | Exemple |
|---|---|---|
| experience | `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` (profil docker) ou `DB_URL` (local) | `postgres-experience`, `5432`, `experience_db` |
| experience | `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | `rabbitmq` |
| experience | `MESSAGING_MAX_ATTEMPTS`, `RESILIENCE_TIMEOUT_MS` | `3`, `3000` |
| experience | `CHAOS_ENABLED` (pannes simulées pour la démonstration, désactivé par défaut) | `false` |
| experience | `EUREKA_URL` | `http://eureka-1:8761/eureka/,http://eureka-2:8762/eureka/` |
| experience | `KEYCLOAK_ISSUER_URI`, `KEYCLOAK_INTERNAL_URL` | `http://localhost:8180/realms/hiddenpath`, `http://keycloak:8080` |
| notification | `MongoDb__ConnectionString`, `MongoDb__DatabaseName` | `mongodb://mongodb:27017` |
| notification | `RabbitMq__Host`, `RabbitMq__User`, `RabbitMq__Password` | `rabbitmq` |
| notification | `Eureka__Client__ServiceUrl` | deux URL Eureka séparées par une virgule |
| notification | `Keycloak__Issuer`, `Keycloak__MetadataAddress` | issuer public / URL interne `.well-known` |
| compose | `DOCKERHUB_USER`, `TAG`, `NOTIFICATION_REPLICAS` | `jasserr`, `1.0.0`, `2` |

Aucun secret n'est versionné : les valeurs de développement sont dans `.env` (non versionné) / `appsettings.Development.json`.

### Lancement

```powershell
docker compose up -d --build
docker compose ps
```

Pour la démonstration des disjoncteurs, le fichier `Backend/experience-service/docker-compose.chaos.yml` active les pannes simulées :

```powershell
docker compose -f docker-compose.yml -f Backend/experience-service/docker-compose.chaos.yml up -d
```

Images Docker des deux services (rien n'est poussé sans `-Push`, ou `--push` pour la version `.sh`) :

```powershell
.\Backend\experience-service\scripts\build-push-images.ps1
```

Collection Postman du parcours de démonstration (31 requêtes avec leurs vérifications) : `Backend/experience-service/postman/hiddenpath-experience-notification.postman_collection.json`. Renseigner la variable de collection `password`, puis lancer les dossiers 0 à 5 dans l'ordre ; avec newman : `npx newman run <fichier> --env-var password=<mot de passe> --delay-request 1500`, en excluant le dossier 6 (flux temps réel, à lancer à la main).

### Écrans Angular (experience et notification)

| Route | Rôle | Contenu |
|---|---|---|
| `/app/experiences/{id}/insights` | guide propriétaire, admin | score de qualité et conseils, vérification de modération avant soumission, dernier rapport, prix conseillé, historique des statuts |
| `/app/experiences/notifications` | authentifié | boîte de réception, notifications en direct, détail des rejets, langue de lecture, types en sourdine |
| `/admin/experiences/dashboard` | admin | tableau de bord sans terme technique : état général, expériences à valider, chiffres par statut, notifications |
| `/admin/experiences/operations` | admin | outbox, disjoncteurs et pannes simulées, trace d'une requête, statistiques des notifications |

### Cycle de vie d'une expérience

```mermaid
stateDiagram-v2
    [*] --> DRAFT : POST /api/experiences
    DRAFT --> PENDING_REVIEW : submit (guide actif + réputation OK)
    REJECTED --> DRAFT : PUT (correction, motif effacé)
    PENDING_REVIEW --> PUBLISHED : validation async OK
    PENDING_REVIEW --> REJECTED : validation async KO (rejectionReason)
    PUBLISHED --> DRAFT : guide.suspended (unpublished)
    PUBLISHED --> ARCHIVED : archivage
    DRAFT --> [*] : DELETE
```

### Soumission → validation → publication → notification

```mermaid
sequenceDiagram
    actor G as Guide
    participant GW as API Gateway
    participant EX as experience-service
    participant GS as guide-service
    participant UR as user-reputation-service
    participant MQ as RabbitMQ (hiddenpath.events)
    participant NS as notification-service
    G->>GW: POST /experience-service/api/experiences/{id}/submit (Bearer)
    GW->>EX: relai + jeton
    EX->>GS: GET profil guide (jeton propagé, CB/Retry)
    EX->>UR: GET réputation (jeton propagé, CB/Retry)
    EX-->>G: 200 PENDING_REVIEW
    EX->>MQ: experience.submitted.v1
    MQ->>EX: experience.validation.queue
    EX->>MQ: experience.published.v1 (ou rejected.v1)
    MQ->>NS: notification-service.experience-events
    NS->>NS: notification guide (MongoDB)
    G->>GW: GET /notification-service/api/notifications/mine
```

### Captures à fournir

Les captures sont à déposer dans `Documentation/captures/` sous les noms indiqués.

| # | Contenu | Fichier |
|---|---|---|
| 1 | Eureka 8761 et 8762 : 2 instances `EXPERIENCE-SERVICE` et 2 `NOTIFICATION-SERVICE` | `eureka-8761.png`, `eureka-8762.png` |
| 2 | `health`, `info`, `metrics` de chaque service (experience : `/actuator/...` ; notification : `/health`, `/info`, `/metrics`) | `actuator-experience.png`, `health-notification.png` |
| 3 | Swagger des deux services | `swagger-experience.png`, `swagger-notification.png` |
| 4 | Appels via la gateway (CRUD, photo, submit, notifications) | `gateway-crud.png`, `gateway-notifications.png` |
| 5 | 401 (sans jeton) et 403 (guide B sur l'expérience du guide A, voyageur qui crée) | `securite-401-403.png` |
| 6 | Circuit breaker : arrêt de `user-reputation-service` puis `guide-reputation` → 503 explicite | `circuit-breaker-503.png` |
| 7 | Load balancing : `/api/experiences/instance` répété (instances différentes) | `load-balancing.png` |


## Technologies

| Couche | Technologies |
|---|---|
| **Frontend** | Angular · TypeScript |
| **Backend (Java)** | Java 17 · Spring Boot 4.x · Spring Cloud 2026.x |
| **Backend (.NET)** | .NET 10 · ASP.NET Core · Steeltoe |
| **Service Discovery** | Spring Cloud Netflix Eureka (HA) |
| **API Gateway** | Spring Cloud Gateway (WebFlux) |
| **Résilience** | Resilience4j (Circuit Breaker) |
| **Sécurité** | Keycloak · OAuth2 · JWT |
| **Messagerie** | RabbitMQ |
| **Bases de données** | PostgreSQL · MongoDB |
| **Documentation** | SpringDoc OpenAPI · Swagger |
| **Conteneurisation** | Docker |

##  Démarrage rapide

### Prérequis
- Java 17+
- .NET 10 SDK
- PostgreSQL (port 5433)
- Docker (pour MongoDB, Keycloak et RabbitMQ)

### Infrastructure (Keycloak, MongoDB, RabbitMQ)

```bash
cd infra
docker compose up -d --wait
```

Détails, identifiants et configuration du realm Keycloak : [infra/README.md](infra/README.md).

### Lancer les services

1. **Eureka Server** (lancer en premier)
   ```bash
   cd Backend/eureka-server
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=peer1
   ```

2. **API Gateway**
   ```bash
   cd Backend/api-gateway
   ./mvnw spring-boot:run
   ```

3. **Microservices** (dans n'importe quel ordre)
   ```bash
   cd Backend/<service-name>
   ./mvnw spring-boot:run
   ```

4. **Notification Service** (.NET)
   ```bash
   cd Backend/notification-service/NotificationService   # MongoDB fourni par infra/
   dotnet run
   ```

### Accès
- **Eureka Dashboard** : `http://localhost:8761`
- **API Gateway** : `http://localhost:8888`
- **Swagger UI (centralisé)** : `http://localhost:8888/swagger-ui.html`

---

<div align="center">

**HiddenPath — Explore Beyond the Ordinary**
*Projet académique de développement web distribué*

</div>
