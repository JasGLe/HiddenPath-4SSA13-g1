import { MenuItem } from '@core/layout/menu';

const group = 'Experiences';

export const EXPERIENCE_MENU: MenuItem[] = [
  { area: 'front', group, order: 20, label: 'Discover experiences', icon: 'explore', link: '/app/experiences' },
  { area: 'front', group, order: 21, label: 'My experiences', icon: 'tour', link: '/app/experiences/mine', roles: ['guide'] },
  { area: 'front', group, order: 22, label: 'New experience', icon: 'add_circle', link: '/app/experiences/new', roles: ['guide'] },
  { area: 'front', group, order: 23, label: 'My notifications', icon: 'notifications', link: '/app/experiences/notifications' },
  { area: 'admin', group, order: 20, label: 'Moderation', icon: 'fact_check', link: '/admin/experiences' },
  { area: 'admin', group, order: 21, label: 'Categories', icon: 'category', link: '/admin/experiences/categories' },
  { area: 'admin', group, order: 22, label: 'Operations', icon: 'monitor_heart', link: '/admin/experiences/operations' },
];