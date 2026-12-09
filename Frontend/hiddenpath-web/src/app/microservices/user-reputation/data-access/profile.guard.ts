import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { CurrentUserStore } from './current-user.store';

/** Needs a HiddenPath profile: none yet -> onboarding, suspended/banned -> blocked page. */
export const profileGuard: CanActivateFn = async () => {
  const router = inject(Router);
  try {
    const state = await inject(CurrentUserStore).load();
    if (state === 'missing') return router.parseUrl('/app/account/onboarding');
    if (state === 'blocked') return router.parseUrl('/app/account/blocked');
    return true;
  } catch {
    return false; // error toast already shown by the interceptor
  }
};
