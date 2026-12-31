import { inject } from '@angular/core';
import { CanActivateFn, RedirectCommand, Router } from '@angular/router';
import { CurrentUserStore } from './current-user.store';

/** Needs a HiddenPath profile: none yet -> onboarding, suspended/banned -> blocked page, service down -> unavailable page. */
export const profileGuard: CanActivateFn = async (_route, target) => {
  const router = inject(Router);
  try {
    const state = await inject(CurrentUserStore).load();
    if (state === 'missing') return router.parseUrl('/app/account/onboarding');
    if (state === 'blocked') return router.parseUrl('/app/account/blocked');
    return true;
  } catch {
    // the address stays the one that was asked for, so a reload tries it again
    const page = router.createUrlTree(['/app/account/unavailable'], { queryParams: { from: target.url } });
    return new RedirectCommand(page, { skipLocationChange: true });
  }
};
