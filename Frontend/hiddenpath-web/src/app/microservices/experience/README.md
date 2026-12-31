# experience (services: experience-service, notification-service)

Calls `experience-service` and `notification-service` through the gateway only:
`http://localhost:8888/experience-service/api` and `http://localhost:8888/notification-service/api`.

| Route | Role | Page |
|---|---|---|
| /app/experiences | any | browse published experiences (filters, paging) |
| /app/experiences/:id | any | experience detail, owner can edit/delete |
| /app/experiences/mine | guide | my experiences, submit for review, delete |
| /app/experiences/new | guide | create an experience |
| /app/experiences/:id/edit | guide | edit an experience |
| /app/experiences/:id/insights | guide (owner), admin | quality score with advice, moderation check before submitting, last moderation report, price suggestion, status history |
| /app/experiences/notifications | logged in | inbox, live notifications, reading language, quiet notification types |
| /admin/experiences | admin | moderation: publish / reject with reason |
| /admin/experiences/categories | admin | categories CRUD |
| /admin/experiences/dashboard | admin | plain-language dashboard: overall state, experiences to review, figures by status, notifications |
| /admin/experiences/operations | admin | event outbox, circuit breakers and simulated failures, trace of a request, notification statistics |

The backend takes the guide id from the JWT (`sub`); the pages never send it.

## Live notifications

`data-access/notification-stream.ts` reads `GET /notifications/stream` (Server-Sent Events) with `fetch`
and the Keycloak bearer token, because the browser `EventSource` cannot send an `Authorization` header.
The page shows "Live" while the stream is open and reconnects 5 seconds after it closed or failed.

## Tests

`npx ng test --watch=false` from `Frontend/hiddenpath-web`. The specs of this folder cover the HTTP
contracts (`data-access/*.spec.ts`), the Server-Sent Events parser and each page.
