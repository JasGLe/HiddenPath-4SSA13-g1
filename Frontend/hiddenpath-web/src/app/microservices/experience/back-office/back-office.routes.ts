import { provideHttpClient, withInterceptors, withRequestsMadeViaParent } from '@angular/common/http';
import { Routes } from '@angular/router';
import { CategoriesApi } from '../data-access/categories.api';
import { ExperiencesApi } from '../data-access/experiences.api';
import { experienceErrorsInterceptor } from '../security/experience-errors.interceptor';

/** Mounted at /admin/experiences by app.routes.ts (the /admin shell already requires the admin role). */
export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    providers: [
      provideHttpClient(withRequestsMadeViaParent(), withInterceptors([experienceErrorsInterceptor])),
      ExperiencesApi, CategoriesApi,
    ],
    children: [
      { path: '', title: 'Experiences moderation', loadComponent: () => import('./experiences.page').then((m) => m.AdminExperiencesPage) },
      { path: 'categories', title: 'Categories', loadComponent: () => import('./categories.page').then((m) => m.AdminCategoriesPage) },
    ],
  },
];
