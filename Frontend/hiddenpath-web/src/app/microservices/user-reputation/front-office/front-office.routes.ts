import { inject } from '@angular/core';
import { Router, Routes } from '@angular/router';
import { authGuard } from '@core/auth/auth.guard';
import { AuthService } from '@core/auth/auth.service';
import { profileGuard } from '../data-access/profile.guard';

/** Mounted at /app/account by app.routes.ts. */
export const FRONT_ROUTES: Routes = [
  { path: 'onboarding', loadComponent: () => import('./onboarding.page').then((m) => m.OnboardingPage) },
  { path: 'blocked', loadComponent: () => import('./account-blocked.page').then((m) => m.AccountBlockedPage) },
  { path: 'unavailable', loadComponent: () => import('./account-unavailable.page').then((m) => m.AccountUnavailablePage) },
  {
    path: '',
    canActivate: [profileGuard],
    children: [
      {
        path: '', pathMatch: 'full', children: [],
        canActivate: [() => {
          const auth = inject(AuthService);
          const home = auth.hasRole('guide') ? 'guide' : auth.hasRole('traveler') ? 'traveler' : 'profile';
          return inject(Router).parseUrl(`/app/account/${home}`);
        }],
      },
      { path: 'profile', title: 'My profile', loadComponent: () => import('./profile.page').then((m) => m.ProfilePage) },
      {
        path: 'become-guide', title: 'Become a guide', canActivate: [authGuard], data: { roles: ['traveler', 'guide'] },
        loadComponent: () => import('./become-guide.page').then((m) => m.BecomeGuidePage),
      },
      { path: 'users/:id', title: 'Profile', loadComponent: () => import('./public-profile.page').then((m) => m.PublicProfilePage) },
      {
        path: 'traveler', canActivate: [authGuard], data: { roles: ['traveler'] },
        children: [
          { path: '', title: 'My traveler profile', loadComponent: () => import('./traveler-dashboard.page').then((m) => m.TravelerDashboardPage) },
          { path: 'to-review', title: 'Experiences to review', loadComponent: () => import('./to-review.page').then((m) => m.ToReviewPage) },
          { path: 'reviews', title: 'My reviews', loadComponent: () => import('./my-reviews.page').then((m) => m.MyReviewsPage) },
        ],
      },
      {
        path: 'guide', canActivate: [authGuard], data: { roles: ['guide'] },
        children: [
          { path: '', title: 'My reputation', loadComponent: () => import('./guide-reputation.page').then((m) => m.GuideReputationPage) },
          { path: 'reviews', title: 'Reviews about me', loadComponent: () => import('./guide-reviews.page').then((m) => m.GuideReviewsPage) },
        ],
      },
    ],
  },
];
