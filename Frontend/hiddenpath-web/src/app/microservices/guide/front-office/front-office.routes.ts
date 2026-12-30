import { provideHttpClient, withInterceptors, withRequestsMadeViaParent } from '@angular/common/http';
import { Routes } from '@angular/router';
import { authGuard } from '@core/auth/auth.guard';
import { GuideApi } from '../data-access/guide.api';
import { guideRoleGuard } from '../security/guide-role.guard';

export const FRONT_ROUTES: Routes = [
  {
    path: '',
    canActivate: [authGuard, guideRoleGuard],
    providers: [
      provideHttpClient(withRequestsMadeViaParent()),
      GuideApi,
    ],
    children: [
      {
        path: '',
        title: 'Guide dashboard',
        loadComponent: () => import('./guide-dashboard.page').then((m) => m.GuideDashboardPage),
      },
      {
        path: 'profile',
        title: 'My guide profile',
        loadComponent: () => import('./guide-profile.page').then((m) => m.GuideProfilePage),
      },
      {
        path: 'availability',
        title: 'My availability',
        loadComponent: () => import('./guide-availability.page').then((m) => m.GuideAvailabilityPage),
      },
      {
        path: 'unavailability',
        title: 'My unavailability',
        loadComponent: () => import('./guide-unavailability.page').then((m) => m.GuideUnavailabilityPage),
      },
    ],
  },
];
