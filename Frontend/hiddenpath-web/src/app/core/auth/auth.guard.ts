import { CanActivateFn, Router } from '@angular/router';
import { inject } from '@angular/core';
import { AuthGuardData, createAuthGuard } from 'keycloak-angular';

/**
 * Logged in + (optional) realm roles from route data: `data: { roles: ['admin'] }`.
 * Any of the listed roles is enough. Not logged in -> Keycloak login page.
 */
export const authGuard = createAuthGuard<CanActivateFn>(async (route, state, auth: AuthGuardData) => {
  if (!auth.authenticated) {
    await auth.keycloak.login({ redirectUri: window.location.origin + state.url });
    return false;
  }
  const required = (route.data['roles'] as string[] | undefined) ?? [];
  const granted = auth.grantedRoles.realmRoles;
  if (required.length === 0 || required.some((r) => granted.includes(r))) {
    return true;
  }
  return inject(Router).parseUrl('/forbidden');
});

/** Sends each role to its home area after login. */
export const homeRedirectGuard: CanActivateFn = createAuthGuard<CanActivateFn>(async (_r, _s, auth) => {
  const router = inject(Router);
  if (!auth.authenticated) {
    return router.parseUrl('/welcome');
  }
  return router.parseUrl(auth.grantedRoles.realmRoles.includes('admin') ? '/admin' : '/app');
});
