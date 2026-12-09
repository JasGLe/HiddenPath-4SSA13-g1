# Infrastructure de développement partagée

Ce dossier lance, avec une seule commande, les trois serveurs dont les microservices HiddenPath ont besoin en local :

| Service | Image | Conteneur | Port(s) hôte | Identifiants par défaut |
|---|---|---|---|---|
| **Keycloak** (OAuth2 / JWT) | `keycloak/keycloak:26.8` | `hiddenpath_keycloak` | `8180` | console admin : `admin` / `admin` |
| **MongoDB** | `mongo:8` | `hiddenpath-mongodb` | `27017` | aucune authentification |
| **RabbitMQ** | `rabbitmq:4-management` | `hiddenpath-rabbitmq` | `5672` (AMQP), `15672` (UI) | `guest` / `guest` |

Les ports et identifiants correspondent à ce que les services attendent déjà
(`application.properties`, `appsettings.json`), il n'y a donc rien à changer côté code.

> PostgreSQL (port `5433`) n'est **pas** inclus ici : chaque service Spring utilise sa propre base.

---

## 1. Prérequis

- [Docker Desktop](https://www.docker.com/products/docker-desktop/) (ou Docker Engine + plugin `docker compose` v2).
- Les ports `8180`, `27017`, `5672` et `15672` doivent être libres.

Vérification rapide :

```bash
docker --version
docker compose version
```

## 2. Démarrer

Depuis la racine du dépôt :

```bash
cd infra
docker compose up -d --wait
```

`--wait` rend la main seulement quand les trois conteneurs sont `healthy`
(Keycloak met 20 à 60 secondes au premier démarrage).

Vérifier l'état :

```bash
docker compose ps
```

## 3. Accès

| Quoi | URL |
|---|---|
| Console d'administration Keycloak | http://localhost:8180/admin (`admin` / `admin`) |
| Issuer du realm HiddenPath | http://localhost:8180/realms/hiddenpath |
| Interface RabbitMQ | http://localhost:15672 (`guest` / `guest`) |
| MongoDB | `mongodb://localhost:27017` (Compass, mongosh, …) |

## 4. Comment les services s'y connectent

Les services tournent **sur la machine hôte** (`./mvnw spring-boot:run`, `dotnet run`) et joignent
l'infrastructure via `localhost` :

- **Keycloak** : `spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:8180/realms/hiddenpath`
  (booking-service, user-reputation-service). Les rôles sont lus dans `realm_access.roles`
  (ex. `hasRole('admin')` dans user-reputation).
- **RabbitMQ** : `spring.rabbitmq.host=localhost`, port `5672`, `guest`/`guest`
  (surchargeable via `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`).
  Les exchanges et queues sont créés automatiquement par les services au démarrage.
- **MongoDB** : `mongodb://localhost:27017`, base `notification_db` (notification-service).
  La base est créée automatiquement à la première écriture.

> ⚠️ `Backend/notification-service/docker-compose.yml` démarre lui aussi un conteneur
> `hiddenpath-mongodb` sur le port 27017. Utilisez **l'un ou l'autre**, pas les deux :
> avec cette infra lancée, démarrez simplement notification-service avec `dotnet run`.

## 5. Keycloak : le realm `hiddenpath`

Au démarrage, Keycloak importe automatiquement tous les fichiers `*.json` du dossier
[`keycloak/import/`](keycloak/import). Si le realm existe déjà, l'import est ignoré : vos
modifications faites dans la console ne sont jamais écrasées.

### 5.1 Exporter le realm (à faire une fois par la personne qui a le realm configuré)

1. Ouvrir http://localhost:8180/admin et sélectionner le realm **hiddenpath**.
2. **Realm settings** → menu **Action** (en haut à droite) → **Partial export**.
3. Cocher **Include groups and roles** et **Include clients**, puis **Export**.
4. Enregistrer le fichier sous `infra/keycloak/import/hiddenpath-realm.json` et le committer.

L'export partiel ne contient **ni les utilisateurs ni les secrets** des clients confidentiels
(ils apparaissent masqués `**********`). Chacun crée donc ses propres utilisateurs de test
(§5.3) et, pour un client confidentiel, régénère le secret dans **Clients → Credentials**.

Pour appliquer un nouvel export à une installation existante, il faut repartir d'une base Keycloak vide :

```bash
docker compose rm -sf keycloak
docker volume rm hiddenpath-infra_keycloak_data
docker compose up -d --wait
```

### 5.2 Configuration manuelle (si aucun export n'est encore disponible)

Dans la console admin :

1. **Create realm** → nom `hiddenpath`.
2. **Realm roles** → **Create role** → `admin`.
3. **Clients** → **Create client** → par exemple `hiddenpath-client`, *Client authentication* **OFF**
   (client public), cocher **Direct access grants** (pour obtenir un token avec curl/Postman).

### 5.3 Créer un utilisateur de test et obtenir un token

1. **Users** → **Add user** : renseigner username, email, prénom, nom, cocher *Email verified*.
   (user-reputation lit `sub`, `email`, `given_name`, `family_name` dans le token.)
2. Onglet **Credentials** → **Set password**, *Temporary* **OFF**.
3. Optionnel : onglet **Role mapping** → **Assign role** → `admin`.

Obtenir un access token :

```bash
curl -s -X POST http://localhost:8180/realms/hiddenpath/protocol/openid-connect/token \
  -d client_id=hiddenpath-client \
  -d grant_type=password \
  -d username=<utilisateur> \
  -d password=<mot de passe>
```

Puis appeler un service avec l'en-tête `Authorization: Bearer <access_token>`.

## 6. Commandes utiles

| Action | Commande (dans `infra/`) |
|---|---|
| Démarrer | `docker compose up -d --wait` |
| Arrêter (données conservées) | `docker compose stop` |
| Arrêter et supprimer les conteneurs (données conservées) | `docker compose down` |
| **Tout réinitialiser** (supprime les données !) | `docker compose down -v` |
| Logs d'un service | `docker compose logs -f keycloak` (ou `mongodb`, `rabbitmq`) |
| Shell Mongo | `docker exec -it hiddenpath-mongodb mongosh` |
| Mettre à jour les images | `docker compose pull && docker compose up -d` |

Les données sont stockées dans les volumes Docker `hiddenpath-infra_keycloak_data`,
`hiddenpath-infra_mongo_data` et `hiddenpath-infra_rabbitmq_data`.

## 7. Personnaliser (ports, mots de passe, version)

Copier `.env.example` en `.env` dans `infra/` et modifier les valeurs (le fichier `.env` est ignoré par git).
Si vous changez un port ou un identifiant, pensez à adapter la configuration du service correspondant
(variables d'environnement `RABBITMQ_*`, `issuer-uri`, `MongoDb__ConnectionString`).

## 8. Dépannage

- **`Conflict. The container name "/hiddenpath-…" is already in use`** : un ancien conteneur
  (créé avec `docker run` ou par le compose de notification-service) porte le même nom.
  Exportez d'abord le realm Keycloak si besoin (§5.1), puis : `docker rm -f hiddenpath_keycloak hiddenpath-mongodb hiddenpath-rabbitmq`.
- **`port is already allocated`** : un autre programme utilise le port ; arrêtez-le ou changez le port dans `.env`.
- **Token refusé (401) par un service** : l'`iss` du token doit être exactement
  `http://localhost:8180/realms/hiddenpath`. Obtenez le token via `localhost:8180`, pas via `127.0.0.1` ni une IP.
- **Keycloak reste `starting`** : `docker compose logs keycloak` ; le premier démarrage peut prendre jusqu'à une minute.
