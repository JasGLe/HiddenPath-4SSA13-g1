import { MenuItem } from '@core/layout/menu';

const group = 'Guide Space';

export const GUIDE_MENU: MenuItem[] = [
  { area: 'front', group, order: 30, label: 'Guide dashboard', icon: 'dashboard', link: '/app/guides', roles: ['guide'] },
  { area: 'front', group, order: 31, label: 'My profile', icon: 'person', link: '/app/guides/profile', roles: ['guide'] },
  { area: 'front', group, order: 32, label: 'Availability', icon: 'calendar_month', link: '/app/guides/availability', roles: ['guide'] },
  { area: 'front', group, order: 33, label: 'Unavailability', icon: 'event_busy', link: '/app/guides/unavailability', roles: ['guide'] },
];
