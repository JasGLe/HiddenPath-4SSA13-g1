# Infrastructure de développement partagée

Ce dossier lance, avec une seule commande, les quatre serveurs dont les microservices HiddenPath ont besoin en local :

| Service | Image | Conteneur | Port(s) hôte | Identifiants par défaut |
|---|---|---|---|---|
| **Keycloak** (OAuth2 / JWT) | `keycloak/keycloak:26.8` | `hiddenpath_keycloak` | `8180` | console admin : `admin` / `admin` |
| **MongoDB** | `mongo:8` | `hiddenpath-mongodb` | `27017` | aucune authentification |
| **RabbitMQ** | `rabbitmq:4-management` | `hiddenpath-rabbitmq` | `5672` (AMQP), `15672` (UI) | `guest` / `guest` |
| **Mailpit** (faux serveur SMTP) | `axllent/mailpit` | `hiddenpath-mailpit` | `1025` (SMTP), `8025` (UI) | aucun |

Les ports et identifiants correspondent à ce que les services attendent déjà
(`application.properties`, `appsettings.json`), il n'y a donc rien à changer côté code.

> PostgreSQL (port `5433`) n'est **pas** inclus ici : chaque service Spring utilise sa propre base.

---

## 1. Prérequis

- [Docker Desktop](https://www.docker.com/products/docker-desktop/) (ou Docker Engine + plugin `docker compose` v2).
- Les ports `8180`, `27017`, `5672`, `15672`, `1025` et `8025` doivent être libres.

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

`--wait` rend la main seulement quand les quatre conteneurs sont `healthy`
(Keycloak met 20 à 60 secondes au premier démarrage).

Vérifier l'état :

```bash
docker compose ps
```

### 2.1 Après un `git pull` qui modifie `infra/`

Le realm n'est importé que si Keycloak démarre sur une base vide. Keycloak n'a **pas de volume** :
sa base vit dans le conteneur, donc le recréer réimporte le realm à jour.

```bash
cd infra
docker compose up -d --wait                                   # crée les nouveaux conteneurs (ex. mailpit)
docker compose up -d --force-recreate --no-deps --wait keycloak  # réimporte le realm
```

⚠️ Recréer Keycloak **efface** tout ce qui a été fait à la main dans la console (utilisateurs créés,
réglages) ; les utilisateurs de test du §5.3 sont recréés automatiquement. Le secret de
`user-reputation-admin` change : mettez à jour `KEYCLOAK_ADMIN_CLIENT_SECRET` (§5.5). Les tokens déjà émis
deviennent invalides : reconnectez-vous dans le front et régénérez vos tokens Postman.
Les autres services Spring n'ont pas besoin d'être redémarrés (ils rechargent les clés de Keycloak tout seuls).

## 3. Accès

| Quoi | URL |
|---|---|
| Console d'administration Keycloak | http://localhost:8180/admin (`admin` / `admin`) |
| Issuer du realm HiddenPath | http://localhost:8180/realms/hiddenpath |
| Interface RabbitMQ | http://localhost:15672 (`guest` / `guest`) |
| MongoDB | `mongodb://localhost:27017` (Compass, mongosh, …) |
| Boîte mail Mailpit (tous les e-mails envoyés en local) | http://localhost:8025 |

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
- **Mailpit (SMTP)** : `spring.mail.host=localhost`, port `1025`, sans authentification
  (surchargeable via `MAIL_HOST`, `MAIL_PORT`). Keycloak, lui, tourne dans Docker et utilise `mailpit:1025`.
  Mailpit **attrape tous les e-mails** : rien n'arrive dans une vraie boîte. Ils sont visibles sur
  http://localhost:8025 (et via l'API `GET http://localhost:8025/api/v1/messages`).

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
(ils apparaissent masqués `**********`). Avant de committer, remettez à la main dans le JSON
les utilisateurs de test (§5.3). Le secret de `user-reputation-admin` n'est volontairement pas
dans le JSON : Keycloak en génère un nouveau à chaque import (§5.5).

Pour appliquer un nouvel export à une installation existante : voir §2.1 (`--force-recreate keycloak`).

### 5.2 Configuration manuelle (si aucun export n'est encore disponible)

Dans la console admin :

1. **Create realm** → nom `hiddenpath`.
2. **Realm roles** → **Create role** → `admin`.
3. **Clients** → **Create client** → par exemple `hiddenpath-client`, *Client authentication* **OFF**
   (client public), cocher **Direct access grants** (pour obtenir un token avec curl/Postman).

### 5.3 Utilisateurs de test et token

Le realm importé contient déjà trois utilisateurs (mot de passe `pass123`) :

| Utilisateur | Rôle | Usage |
|---|---|---|
| `traveler1` | `traveler` | Front office voyageur |
| `guide1` | `guide` | Front office guide |
| `admin1` | `admin` | Back office (`/admin`) |

Pour créer un autre utilisateur à la main :

1. **Users** → **Add user** : renseigner username, email, prénom, nom, cocher *Email verified*.
   (user-reputation lit `sub`, `email`, `given_name`, `family_name` dans le token.)
2. Onglet **Credentials** → **Set password**, *Temporary* **OFF**.
3. Optionnel : onglet **Role mapping** → **Assign role** → `admin`.

Obtenir un access token :

```bash
curl -s -X POST http://localhost:8180/realms/hiddenpath/protocol/openid-connect/token \
  -d client_id=hiddenpath-frontend \
  -d grant_type=password \
  -d username=<utilisateur> \
  -d password=<mot de passe>
```

Puis appeler un service avec l'en-tête `Authorization: Bearer <access_token>`.

### 5.4 E-mails Keycloak (SMTP → Mailpit)

Le realm importé est déjà configuré : **Realm settings → Email** = hôte `mailpit`, port `1025`,
expéditeur `no-reply@hiddenpath.local` (« HiddenPath »), sans SSL ni authentification ;
« Mot de passe oublié » est activé et la langue par défaut est le **français**.

Le realm n'est importé que s'il n'existe pas encore. Sur un Keycloak déjà lancé, faites-le à la main
(ou repartez d'une base vide, §5.1) :

1. **Realm settings → Email** : *From* `no-reply@hiddenpath.local`, *From display name* `HiddenPath`,
   *Host* `mailpit`, *Port* `1025`, *Encryption* aucune, *Authentication* désactivée → **Save**.
2. **Realm settings → Login** : activer **Forgot password**.
3. **Realm settings → Localization** : *Internationalization* ON, langues `fr` et `en`, défaut `fr`.
4. Tester : bouton **Test connection** de l'onglet Email (il faut une adresse e-mail sur votre compte
   admin `master`), puis vérifier dans http://localhost:8025.

La vérification de l'adresse e-mail à l'inscription (*Verify email*) reste **désactivée**.

### 5.5 Client `user-reputation-admin` (API admin Keycloak)

user-reputation-service utilise ce client confidentiel (compte de service avec `manage-users` et
`view-users` de `realm-management`, scope par défaut `kc-admin-api`) pour donner le rôle `guide`
quand un admin approuve une candidature. Le secret n'est pas dans le realm : Keycloak en génère un
à l'import, propre à chaque machine.

1. http://localhost:8180/admin → realm **hiddenpath** → **Clients** → `user-reputation-admin` →
   onglet **Credentials** → copier le **Client secret**.
2. Dans IntelliJ (configuration de lancement de user-reputation-service → *Environment variables*) :
   `KEYCLOAK_ADMIN_CLIENT_SECRET=<secret copié>`, puis relancer le service.

⚠️ Le secret **change à chaque fois que Keycloak est recréé** (§2.1) : recopiez-le et relancez
user-reputation-service. Uniquement utile à la personne qui lance user-reputation-service.

### 5.6 Theme de connexion `hiddenpath`

Les fichiers du theme sont dans `keycloak/themes/hiddenpath/login/` et montes en lecture seule dans le
conteneur via un volume Docker. En mode `start-dev`, Keycloak ne met pas les themes en cache :
**toute modification CSS ou FTL est visible apres un simple rafraichissement du navigateur**
(pas besoin de redemarrer le conteneur).

Fichiers :

| Fichier | Role |
|---|---|
| `theme.properties` | Herite de `keycloak.v2`, charge `hiddenpath.css` apres les styles PatternFly |
| `resources/css/hiddenpath.css` | Surcharges CSS (couleurs, typographie, carte, boutons, responsive) |
| `resources/img/logo.svg` | Logo chip (carre arrondi gradient + boussole blanche) |
| `messages/messages_fr.properties` | Titres personnalises en francais |
| `messages/messages_en.properties` | Titres personnalises en anglais |

**Appliquer le theme :**

- **Premiere installation / recréation** : le realm JSON contient `"loginTheme": "hiddenpath"`,
  donc `docker compose up -d --wait keycloak` (ou `--force-recreate`) l'applique automatiquement.
- **Sur un Keycloak existant (sans recréer)** : admin console http://localhost:8180/admin → realm
  **hiddenpath** → **Realm settings** → **Themes** → *Login theme* = `hiddenpath` → **Save**.
  Ou en ligne de commande :
  ```zsh
  docker exec hiddenpath_keycloak /opt/keycloak/bin/kcadm.sh config credentials --server http://localhost:8080 --realm master --user admin --password admin
  docker exec hiddenpath_keycloak /opt/keycloak/bin/kcadm.sh update realms/hiddenpath -s loginTheme=hiddenpath
  ```

Si le theme n'apparait pas dans la liste, le volume n'est pas monte :
`docker exec hiddenpath_keycloak ls /opt/keycloak/themes/hiddenpath/login`.

## 6. Commandes utiles

| Action | Commande (dans `infra/`) |
|---|---|
| Démarrer | `docker compose up -d --wait` |
| Arrêter (données conservées) | `docker compose stop` |
| Arrêter et supprimer les conteneurs (données Mongo/RabbitMQ conservées, Keycloak réimporté) | `docker compose down` |
| **Tout réinitialiser** (supprime les données !) | `docker compose down -v` |
| Logs d'un service | `docker compose logs -f keycloak` (ou `mongodb`, `rabbitmq`, `mailpit`) |
| Vider la boîte Mailpit | bouton *Delete all* sur http://localhost:8025 |
| Shell Mongo | `docker exec -it hiddenpath-mongodb mongosh` |
| Mettre à jour les images | `docker compose pull && docker compose up -d` |

Les données sont stockées dans les volumes Docker `hiddenpath-infra_mongo_data` et
`hiddenpath-infra_rabbitmq_data`. Keycloak n'a pas de volume : un conteneur recréé repart du realm importé.

## 7. Personnaliser (ports, mots de passe, version)

Créer un fichier `.env` dans `infra/` (ex. `KEYCLOAK_PORT=8181`) : `docker compose` le lit automatiquement.
Variables disponibles : `KEYCLOAK_VERSION`, `KEYCLOAK_PORT`, `KEYCLOAK_PUBLIC_URL`, `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD`,
`MONGO_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`, `RABBITMQ_PORT`, `RABBITMQ_UI_PORT`,
`MAILPIT_VERSION`, `MAILPIT_SMTP_PORT`, `MAILPIT_UI_PORT`.
Si vous changez un port ou un identifiant, pensez à adapter la configuration du service correspondant
(variables d'environnement `RABBITMQ_*`, `issuer-uri`, `MongoDb__ConnectionString`).

## 8. Dépannage

- **`Conflict. The container name "/hiddenpath-…" is already in use`** : un ancien conteneur
  (créé avec `docker run` ou par le compose de notification-service) porte le même nom.
  Exportez d'abord le realm Keycloak si besoin (§5.1), puis : `docker rm -f hiddenpath_keycloak hiddenpath-mongodb hiddenpath-rabbitmq hiddenpath-mailpit`.
- **`port is already allocated`** : un autre programme utilise le port ; arrêtez-le ou changez le port dans `.env`.
- **Token refusé (401) par un service** : l'`iss` du token doit être exactement
  `http://localhost:8180/realms/hiddenpath`. Keycloak a une URL publique fixe (`KC_HOSTNAME`), donc
  l'`iss` est le même que le token soit demandé via `localhost:8180`, `127.0.0.1:8180` ou `keycloak:8080`
  (depuis un conteneur). Si vous changez `KEYCLOAK_PORT`, mettez aussi `KEYCLOAK_PUBLIC_URL` dans `.env`
  et l'`issuer-uri` des services. Vérifiez l'`iss` sur https://jwt.io ou avec `jq` (voir SECURITY-TESTS).
- **Keycloak reste `starting`** : `docker compose logs keycloak` ; le premier démarrage peut prendre jusqu'à une minute.
- **« Keycloak admin client is not configured »** à l'approbation d'un guide : `KEYCLOAK_ADMIN_CLIENT_SECRET`
  n'est pas défini (§5.5). Une erreur 503 « admin API call failed » : secret faux ou realm ancien → §2.1.
- **Aucun e-mail dans Mailpit** : vérifier que le conteneur `hiddenpath-mailpit` tourne. Un e-mail
  qui échoue est réessayé 3 fois puis placé dans la queue `user-reputation.mail.dlq` (UI RabbitMQ) ;
  l'historique est visible via `GET /api/admin/mails?status=FAILED` (rôle admin).
