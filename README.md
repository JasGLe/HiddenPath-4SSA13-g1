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
