import { Routes } from '@angular/router';
import { authGuard } from '@core/auth/auth.guard';

/** Mounted at /app/experiences by app.routes.ts. */
export const FRONT_ROUTES: Routes = [
  { path: '', title: 'Experiences', loadComponent: () => import('./experiences-list.page').then((m) => m.ExperiencesListPage) },
  {
    path: 'mine', title: 'My experiences', canActivate: [authGuard], data: { roles: ['guide'] },
    loadComponent: () => import('./my-experiences.page').then((m) => m.MyExperiencesPage),
  },
  {
    path: 'new', title: 'New experience', canActivate: [authGuard], data: { roles: ['guide'] },
    loadComponent: () => import('./experience-form.page').then((m) => m.ExperienceFormPage),
  },
  { path: ':id', title: 'Experience', loadComponent: () => import('./experience-detail.page').then((m) => m.ExperienceDetailPage) },
  {
    path: ':id/edit', title: 'Edit experience', canActivate: [authGuard], data: { roles: ['guide'] },
    loadComponent: () => import('./experience-form.page').then((m) => m.ExperienceFormPage),
  },
];