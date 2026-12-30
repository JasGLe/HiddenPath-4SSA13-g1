/**
 * Public API of the user-reputation microservice frontend (owner: Jasser).
 * Other services import only from '@ms/user-reputation'.
 */
export { FRONT_ROUTES } from './front-office/front-office.routes';
export { ADMIN_ROUTES } from './back-office/back-office.routes';
export { USER_REPUTATION_MENU } from './menu';

// Reusable by other services (e.g. show a guide's trust level on an experience card).
export { TrustLevelBadge, TravelerBadgeChip } from './ui/level-badges';
export { StarRating } from './ui/star-rating';
export { UsersApi } from './data-access/users.api';
export { CurrentUserStore } from './data-access/current-user.store';
export { profileGuard } from './data-access/profile.guard';
export type { User, TrustLevel, TravelerBadge, Reputation } from './data-access/models';
