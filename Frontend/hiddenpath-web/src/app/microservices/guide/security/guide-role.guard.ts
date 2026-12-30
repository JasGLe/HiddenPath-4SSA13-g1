import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { ExperienceSession } from '../../experience/data-access/session';

export const guideRoleGuard: CanActivateFn = () => {
  const session = inject(ExperienceSession);

  if (session.isGuide()) {
    return true;
  }

  return inject(Router).parseUrl('/forbidden');
};
