import { MenuItem } from '@core/layout/menu';

const group = 'My account';
const admin = 'Users & reputation';

export const USER_REPUTATION_MENU: MenuItem[] = [
  { area: 'front', group, order: 10, label: 'My traveler profile', icon: 'public', link: '/app/account/traveler', roles: ['traveler'] },
  { area: 'front', group, order: 11, label: 'Experiences to review', icon: 'rate_review', link: '/app/account/traveler/to-review', roles: ['traveler'] },
  { area: 'front', group, order: 12, label: 'My reviews', icon: 'reviews', link: '/app/account/traveler/reviews', roles: ['traveler'] },
  { area: 'front', group, order: 13, label: 'My reputation', icon: 'workspace_premium', link: '/app/account/guide', roles: ['guide'] },
  { area: 'front', group, order: 14, label: 'Reviews about me', icon: 'forum', link: '/app/account/guide/reviews', roles: ['guide'] },
  { area: 'front', group, order: 15, label: 'My profile', icon: 'person', link: '/app/account/profile' },
  { area: 'front', group, order: 16, label: 'Become a guide', icon: 'badge', link: '/app/account/become-guide', roles: ['traveler'], hideForRoles: ['guide'] },
  { area: 'admin', group: admin, order: 10, label: 'Overview', icon: 'dashboard', link: '/admin/reputation' },
  { area: 'admin', group: admin, order: 11, label: 'Users', icon: 'group', link: '/admin/reputation/users' },
  { area: 'admin', group: admin, order: 12, label: 'Reports', icon: 'flag', link: '/admin/reputation/reports' },
  { area: 'admin', group: admin, order: 12.5, label: 'Guide applications', icon: 'badge', link: '/admin/reputation/guide-applications' },
  { area: 'admin', group: admin, order: 12.7, label: 'Suspension appeals', icon: 'gavel', link: '/admin/reputation/appeals' },
  { area: 'admin', group: admin, order: 13, label: 'Reviews', icon: 'reviews', link: '/admin/reputation/reviews' },
];
