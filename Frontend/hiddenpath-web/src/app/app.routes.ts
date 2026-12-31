
import { Routes } from '@angular/router';
import { authGuard, homeRedirectGuard } from '@core/auth/auth.guard';
import { Shell } from '@core/layout/shell';
import { ForbiddenPage, NotFoundPage, WelcomePage } from '@core/pages/simple-pages';

/**
 * Team routes. Each microservice plugs in with ONE lazy line in /app (front office)
 * and/or /admin (back office). Keep service-specific routes inside the service folder.
 */
export const routes: Routes = [
  { path: '', pathMatch: 'full', canActivate: [homeRedirectGuard], children: [] },
  { path: 'welcome', component: WelcomePage },
  { path: 'forbidden', component: ForbiddenPage },
  {
    path: 'app',
    component: Shell,
    data: { area: 'front' },
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', loadComponent: () => import('@core/pages/home/front-home').then((m) => m.FrontHomePage) },
      { path: 'account', loadChildren: () => import('@ms/user-reputation').then((m) => m.FRONT_ROUTES) },
      { path: 'experiences', loadChildren: () => import('@ms/experience').then((m) => m.FRONT_ROUTES) },
      { path: 'guides', loadChildren: () => import('@ms/guide').then((m) => m.FRONT_ROUTES) },
      // linked from the "account banned" email
      { path: 'support', redirectTo: 'account/blocked' },
      { path: '**', component: NotFoundPage },
    ],
  },
  {
    path: 'admin',
    component: Shell,
    data: { area: 'admin', roles: ['admin'] },
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', loadComponent: () => import('@core/pages/home/admin-home').then((m) => m.AdminHomePage) },
      { path: 'reputation', loadChildren: () => import('@ms/user-reputation').then((m) => m.ADMIN_ROUTES) },
      { path: 'experiences', loadChildren: () => import('@ms/experience').then((m) => m.ADMIN_ROUTES) },
      { path: '**', component: NotFoundPage },
    ],
  },
  { path: '**', component: NotFoundPage },
];
