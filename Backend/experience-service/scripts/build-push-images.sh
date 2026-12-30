#!/usr/bin/env sh
# Construit les images Docker de experience-service et notification-service, et les pousse sur demande.
#
# Les noms d'image viennent du docker-compose.yml racine :
#   <DOCKERHUB_USER>/hiddenpath-experience-service:<TAG>
#   <DOCKERHUB_USER>/hiddenpath-notification-service:<TAG>
# DOCKERHUB_USER et TAG sont lus dans l'environnement, sinon dans le fichier .env racine.
# Rien n'est pousse sans l'option --push (et un "docker login" fait au prealable).
#
# Usage : ./Backend/experience-service/scripts/build-push-images.sh [--push]
set -eu

root="$(cd "$(dirname "$0")/../../.." && pwd)"
push=false
for arg in "$@"; do
  case "$arg" in
    --push) push=true ;;
    *) echo "Option inconnue : $arg" >&2; exit 2 ;;
  esac
done

read_dotenv() {
  [ -f "$root/.env" ] || return 0
  grep -E "^[[:space:]]*$1[[:space:]]*=" "$root/.env" | tail -n 1 | cut -d= -f2- | tr -d '\r' | sed 's/^[[:space:]]*//;s/[[:space:]]*$//'
}

DOCKERHUB_USER="${DOCKERHUB_USER:-$(read_dotenv DOCKERHUB_USER)}"
TAG="${TAG:-$(read_dotenv TAG)}"
TAG="${TAG:-1.0.0}"
if [ -z "$DOCKERHUB_USER" ]; then
  echo "DOCKERHUB_USER introuvable : exportez-le ou renseignez-le dans .env." >&2
  exit 1
fi
export DOCKERHUB_USER TAG

# the positional parameters now hold the services to build
set -- experience-service notification-service

cd "$root"
echo "Construction de $* pour $DOCKERHUB_USER avec le tag $TAG"
docker compose build "$@"

for service in "$@"; do
  image="$DOCKERHUB_USER/hiddenpath-$service:$TAG"
  id="$(docker image inspect "$image" --format '{{.Id}}')"
  echo "ok  $image  $id"
done

if [ "$push" = true ]; then
    docker compose push "$@"
  echo "Images poussees."
else
  echo "Images construites, rien n'a ete pousse (ajoutez --push pour publier)."
fi
