# experience (service: experience-service)

Calls only `experience-service` through the gateway: `http://localhost:8888/experience-service/api`.

| Route | Role | Page |
|---|---|---|
| /app/experiences | any | browse published experiences (filters, paging) |
| /app/experiences/:id | any | experience detail, owner can edit/delete |
| /app/experiences/mine | guide | my experiences, publish, delete |
| /app/experiences/new | guide | create an experience |
| /app/experiences/:id/edit | guide | edit an experience |
| /admin/experiences | admin | moderation: publish / reject with reason |
| /admin/experiences/categories | admin | categories CRUD |

The guide id sent to the backend is the id of the logged-in user (`CurrentUserStore` from `@ms/user-reputation`).