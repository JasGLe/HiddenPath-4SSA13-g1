import { Routes } from '@angular/router';

/** Mounted at /admin/experiences by app.routes.ts (the /admin shell already requires the admin role). */
export const ADMIN_ROUTES: Routes = [
  { path: '', title: 'Experiences moderation', loadComponent: () => import('./experiences.page').then((m) => m.AdminExperiencesPage) },
  { path: 'categories', title: 'Categories', loadComponent: () => import('./categories.page').then((m) => m.AdminCategoriesPage) },
];