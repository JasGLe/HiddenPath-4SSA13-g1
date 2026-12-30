import { provideHttpClient, withInterceptors, withRequestsMadeViaParent } from '@angular/common/http';
import { Routes } from '@angular/router';
import { authGuard } from '@core/auth/auth.guard';
import { CategoriesApi } from '../data-access/categories.api';
import { ExperiencesApi } from '../data-access/experiences.api';
import { ExperienceImagesApi } from '../data-access/images.api';
import { ExperienceInsightsApi } from '../data-access/insights.api';
import { NotificationsApi } from '../data-access/notifications.api';
import { experienceErrorsInterceptor } from '../security/experience-errors.interceptor';
import { experienceRoleGuard } from '../security/experience-role.guard';

const GUIDE_OR_ADMIN = { roles: ['guide', 'admin'] };

/**
 * Mounted at /app/experiences by app.routes.ts. The route-level HttpClient adds the experience
 * error interceptor, then delegates to the root one (Keycloak bearer token, global errors).
 */
export const FRONT_ROUTES: Routes = [
  {
    path: '',
    providers: [
      provideHttpClient(withRequestsMadeViaParent(), withInterceptors([experienceErrorsInterceptor])),
      ExperiencesApi, CategoriesApi, ExperienceImagesApi, NotificationsApi, ExperienceInsightsApi,
    ],
    children: [
      { path: '', title: 'Experiences', loadComponent: () => import('./experiences-list.page').then((m) => m.ExperiencesListPage) },
      {
        path: 'mine', title: 'My experiences', canActivate: [authGuard, experienceRoleGuard], data: GUIDE_OR_ADMIN,
        loadComponent: () => import('./my-experiences.page').then((m) => m.MyExperiencesPage),
      },
      {
        path: 'new', title: 'New experience', canActivate: [authGuard, experienceRoleGuard], data: GUIDE_OR_ADMIN,
        loadComponent: () => import('./experience-form.page').then((m) => m.ExperienceFormPage),
      },
      {
        path: 'notifications', title: 'My notifications', canActivate: [authGuard],
        loadComponent: () => import('./notifications.page').then((m) => m.NotificationsPage),
      },
      { path: ':id', title: 'Experience', loadComponent: () => import('./experience-detail.page').then((m) => m.ExperienceDetailPage) },
      {
        path: ':id/edit', title: 'Edit experience', canActivate: [authGuard, experienceRoleGuard], data: GUIDE_OR_ADMIN,
        loadComponent: () => import('./experience-form.page').then((m) => m.ExperienceFormPage),
      },
      {
        path: ':id/insights', title: 'Experience insights', canActivate: [authGuard, experienceRoleGuard], data: GUIDE_OR_ADMIN,
        loadComponent: () => import('./experience-insights.page').then((m) => m.ExperienceInsightsPage),
      },
    ],
  },
];
