# user-reputation (owner: Jasser)

Calls only `user-reputation-service` through the gateway: `http://localhost:8888/user-reputation-service/api`.
Needs the backend patch with `GET /api/users`, `authorId` / `targetId` filters and the gateway CORS config.

| Route | Role | Page |
|---|---|---|
| /app/account/onboarding | any | create profile on first login (POST /api/users) |
| /app/account/profile | any | view / edit my profile |
| /app/account/users/:id | any | public profile, report user |
| /app/account/traveler | traveler | badge, stats, next badge |
| /app/account/traveler/to-review | traveler | reviewable experiences + review dialog |
| /app/account/traveler/reviews | traveler | my reviews, delete |
| /app/account/guide | guide | trust level, rating distribution, recompute |
| /app/account/guide/reviews | guide | reviews about me, report review |
| /admin/reputation | admin | counters + latest pending reports |
| /admin/reputation/users(/:id) | admin | users list / detail, activate-suspend-ban |
| /admin/reputation/reports | admin | reports by status, decision dialog |
| /admin/reputation/reviews | admin | review moderation |

Every `/app/account/**` page (except onboarding/blocked) uses `profileGuard`: no profile yet -> onboarding,
SUSPENDED/BANNED -> blocked page. Other services can reuse `profileGuard`, `CurrentUserStore` and `TrustLevelBadge`
from `@ms/user-reputation`.
