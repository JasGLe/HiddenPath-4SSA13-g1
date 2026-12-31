# Smart Itinerary Service (`itinerary-service`)

Microservice de génération et de gestion d'itinéraires touristiques personnalisés pour la plateforme **HiddenPath**.

## Technologies
- Java 17, Spring Boot `4.1.3`, Spring Cloud `2025.1.5`
- PostgreSQL (`itinerary_db`) + Spring Data JPA / Hibernate
- Eureka Client (découverte de services)
- OpenFeign (communication synchrone avec `experience-service` et `guide-service`)
- RabbitMQ / Spring AMQP (communication asynchrone via la queue durable `itineraryQueue`)
- Springdoc OpenAPI / Swagger UI (`/swagger-ui.html`, `/v3/api-docs`)
- Spring Boot Actuator (`/actuator/health`, `/actuator/info`, `/actuator/metrics`)

## Endpoints REST (`/api/v1/itineraries`)

| Méthode | Endpoint | Description | Codes HTTP |
|---|---|---|---|
| `POST` | `/api/v1/itineraries/generate` | Générer un itinéraire personnalisé (appelle `experience-service` + publie `ItineraryCreated`) | `201`, `400`, `502`, `503` |
| `GET` | `/api/v1/itineraries` | Lister les itinéraires (filtres optionnels `userId`, `destination`) | `200` |
| `GET` | `/api/v1/itineraries/user/{userId}` | Lister les itinéraires d'un utilisateur | `200` |
| `GET` | `/api/v1/itineraries/{id}` | Consulter un itinéraire enrichi avec les détails des expériences | `200`, `404` |
| `PUT` | `/api/v1/itineraries/{id}` | Modifier un itinéraire (publie `ItineraryUpdated`) | `200`, `400`, `404` |
| `DELETE` | `/api/v1/itineraries/{id}` | Supprimer un itinéraire | `204`, `404` |
| `POST` | `/api/v1/itineraries/{id}/items` | Ajouter une expérience à un itinéraire (`PUBLISHED`, sans doublon) | `201`, `400`, `404`, `409`, `502`, `503` |
| `GET` | `/api/v1/itineraries/experiences/{experienceId}` | Endpoint de test OpenFeign vers `experience-service` | `200`, `404`, `502`, `503` |
| `GET` | `/api/v1/itineraries/guides/{guideId}/availability/check` | Endpoint de test OpenFeign vers `guide-service` | `200`, `400`, `404`, `502`, `503` |

Documentation interactive :
- Swagger UI : `http://localhost:8084/swagger-ui.html` (ou via l'API Gateway)
- OpenAPI JSON : `http://localhost:8084/v3/api-docs`

## Communication inter-services
- **Synchrone (OpenFeign)** :
  - `ExperienceClient` → `@FeignClient(name = "experience-service")` (`GET /api/experiences`, `GET /api/experiences/{id}`)
  - `GuideClient` → `@FeignClient(name = "guide-service")` (`GET /api/v1/guides/{id}`, `GET /api/v1/guides/{guideId}/availability/check`)
- **Asynchrone (RabbitMQ)** :
  - Queue durable déclarée : `itineraryQueue`
  - Événements texte publiés : `ItineraryCreated`, `ItineraryUpdated`

## Variables d'environnement (compatible Docker)
| Variable | Défaut | Description |
|---|---|---|
| `SERVER_PORT` | `8084` | Port HTTP |
| `DB_URL` | `jdbc:postgresql://localhost:5432/itinerary_db` | URL JDBC PostgreSQL |
| `DB_USERNAME` | `postgres` | Utilisateur PostgreSQL |
| `DB_PASSWORD` | — | Mot de passe PostgreSQL (à configurer en variable d'environnement avant push) |
| `EUREKA_ENABLED` | `true` | Active/désactive Eureka |
| `EUREKA_URL` | `http://localhost:8761/eureka/,http://localhost:8762/eureka/` | URLs Eureka |
| `RABBITMQ_HOST` | `localhost` | Hôte RabbitMQ |
| `RABBITMQ_PORT` | `5672` | Port AMQP RabbitMQ |
| `RABBITMQ_USERNAME` | `guest` | Utilisateur RabbitMQ |
| `RABBITMQ_PASSWORD` | `guest` | Mot de passe RabbitMQ |

## Lancement
Ordre de démarrage recommandé :
1. PostgreSQL (`itinerary_db`)
2. RabbitMQ (`http://localhost:15672`)
3. `eureka-server` (`8761` / `8762`)
4. `experience-service` (et `guide-service`)
5. `itinerary-service` (`./mvnw spring-boot:run`)

## Build Docker
```bash
docker build -t hiddenpath/itinerary-service .
```

## Tests unitaires
```bash
./mvnw test -Dtest=ItineraryServiceImplTest
```
