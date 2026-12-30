# HiddenPath web (Angular) image: build with Node, serve the static files with nginx.
# The app only talks to the api-gateway (http://localhost:8888) and Keycloak (http://localhost:8180)
# from the browser, so it needs no backend address inside the container.
# Build: docker build -t jasserr/hiddenpath-web:1.0.0 Frontend/hiddenpath-web

# ---- Stage 1: production build ----
FROM --platform=$BUILDPLATFORM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production

# ---- Stage 2: nginx ----
FROM nginx:1.29-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/hiddenpath-web/browser /usr/share/nginx/html
EXPOSE 80
VOLUME ["/var/log/nginx"]
HEALTHCHECK --interval=10s --timeout=3s --retries=3 \
    CMD wget -q --spider http://127.0.0.1/ || exit 1
