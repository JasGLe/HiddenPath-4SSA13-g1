import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { ExperienceSession } from '../data-access/session';

/**
 * Role guard of the experience pages: `data: { roles: ['guide', 'admin'] }`.
 * Runs after the core authGuard (which handles the Keycloak login): a traveler who opens
 * /app/experiences/new is sent to /forbidden instead of seeing a form the API would refuse (403).
 */
export const experienceRoleGuard: CanActivateFn = (route) => {
  const session = inject(ExperienceSession);
  const required = (route.data['roles'] as string[] | undefined) ?? [];
  if (required.length === 0 || required.some((r) => session.roles().includes(r))) {
    return true;
  }
  return inject(Router).parseUrl('/forbidden');
};
