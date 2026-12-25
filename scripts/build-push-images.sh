#!/usr/bin/env bash
# Builds and pushes the versioned Docker images of experience-service and notification-service.
#
#   DOCKERHUB_USER=<your account> TAG=1.0.0 ./scripts/build-push-images.sh
#   PUSH=false ./scripts/build-push-images.sh      # build only
#
# Each image is tagged <user>/<name>:<TAG> and <user>/<name>:latest.
# Run "docker login" once before pushing. On Windows: Git Bash or WSL.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
USER_NS="${DOCKERHUB_USER:?set DOCKERHUB_USER (your Docker Hub account)}"
TAG="${TAG:-1.0.0}"
PUSH="${PUSH:-true}"
BUILD_ID="${BUILD_ID:-$(git -C "$ROOT" rev-parse --short HEAD 2>/dev/null || echo local)}"

build() {
  local name="$1" context="$2"
  local image="${USER_NS}/${name}"
  echo "==> ${image}:${TAG} (build ${BUILD_ID}) from ${context}"
  docker build --build-arg BUILD_ID="${BUILD_ID}" \
    --label "org.opencontainers.image.version=${TAG}" \
    --label "org.opencontainers.image.revision=${BUILD_ID}" \
    -t "${image}:${TAG}" -t "${image}:latest" "${ROOT}/${context}"
  if [[ "${PUSH}" == "true" ]]; then
    docker push "${image}:${TAG}"
    docker push "${image}:latest"
  fi
}

build hiddenpath-experience-service   Backend/experience-service
build hiddenpath-notification-service Backend/notification-service/NotificationService

echo
echo "Done. In .env: DOCKERHUB_USER=${USER_NS} and TAG=${TAG} (or EXPERIENCE_TAG / NOTIFICATION_TAG)."
docker images --filter "reference=${USER_NS}/hiddenpath-*" --format "table {{.Repository}}\t{{.Tag}}\t{{.Size}}"
