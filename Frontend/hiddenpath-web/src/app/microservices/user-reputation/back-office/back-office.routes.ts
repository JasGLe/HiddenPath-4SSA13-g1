import { Routes } from '@angular/router';

/** Mounted at /admin/reputation by app.routes.ts (the /admin shell already requires the admin role). */
export const ADMIN_ROUTES: Routes = [
  { path: '', title: 'Users & reputation', loadComponent: () => import('./overview.page').then((m) => m.OverviewPage) },
  { path: 'users', title: 'Users', loadComponent: () => import('./users.page').then((m) => m.UsersPage) },
  { path: 'users/:id', title: 'User', loadComponent: () => import('./user-detail.page').then((m) => m.UserDetailPage) },
  { path: 'reports', title: 'Reports', loadComponent: () => import('./reports.page').then((m) => m.ReportsPage) },
  { path: 'guide-applications', title: 'Guide applications', loadComponent: () => import('./guide-applications.page').then((m) => m.GuideApplicationsPage) },
  { path: 'appeals', title: 'Suspension appeals', loadComponent: () => import('./appeals.page').then((m) => m.AppealsPage) },
  { path: 'reviews', title: 'Reviews', loadComponent: () => import('./reviews.page').then((m) => m.ReviewsPage) },
];
