# HiddenPath web (Angular 21)

One Angular app for the whole team: FrontOffice (`/app`, travelers and guides) and BackOffice (`/admin`, admins).
Every backend call goes through the **api-gateway** (`http://localhost:8888/<service-id>/api/...`).

## Run

```zsh
cd Frontend/hiddenpath-web
npm install        # npm 11+ recommended (npm 10.9 can crash on this dependency tree)
npm start          # http://localhost:4200
```

Needs Keycloak (8180, realm `hiddenpath`, client `hiddenpath-frontend`), Eureka and the api-gateway (8888) running,
plus the microservices you use. Settings: `src/environments/environment.ts`.

Other scripts: `npm test` (Vitest), `npm run build`.

## Structure

```
src/app/
  core/            TEAM   auth (Keycloak, guards), http (gateway URL, error toast), layout (shell + menu), pages
  shared/ui/       TEAM   generic UI: page header, status chip, empty state, confirm dialog, toast
  microservices/
    <service>/     ONE OWNER PER FOLDER
      data-access/   API services + models, calls only serviceUrl('<service-id>')
      ui/            components specific to this service
      front-office/  pages for /app/...
      back-office/   pages for /admin/...
      menu.ts        side menu entries (provideMenu in app.config.ts)
      index.ts       public API: FRONT_ROUTES, ADMIN_ROUTES, MENU, anything other services may reuse
```

## Rules

1. Only touch your own `microservices/<service>/` folder. Changes to `core/` or `shared/` go in a separate, small PR the team agrees on.
2. Import other code only through the aliases `@core/*`, `@shared/*`, and another service's public API `@ms/<service>` (its `index.ts`), never its internal files.
3. Plug a service in with one lazy line in `app.routes.ts` (`/app/<prefix>` and/or `/admin/<prefix>`) and one `provideMenu(...)` line in `app.config.ts`.
4. UI is Angular Material 21; standalone components, signals, `@if`/`@for`, `inject()`, zoneless.
5. Roles come from Keycloak realm roles (`admin`, `guide`, `traveler`): `canActivate: [authGuard], data: { roles: [...] }`.
