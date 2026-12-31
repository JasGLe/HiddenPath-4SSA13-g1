import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, RedirectCommand, Router, RouterStateSnapshot } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from '@core/auth/auth.service';
import { AppealsApi } from '../data-access/appeals.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { profileGuard } from '../data-access/profile.guard';
import { UsersApi } from '../data-access/users.api';
import { AccountBlockedPage } from './account-blocked.page';
import { ToReviewPage } from './to-review.page';

const down = new HttpErrorResponse({ status: 503, error: { reason: 'Réponse en erreur du service' } });

describe('pages when a service is down', () => {
  it('to review: says so instead of "all caught up", then loads on Try again', () => {
    const reviewableExperiences = vi.fn().mockReturnValueOnce(throwError(() => down)).mockReturnValueOnce(of([]));
    TestBed.configureTestingModule({ providers: [{ provide: UsersApi, useValue: { reviewableExperiences } }] });
    const f = TestBed.createComponent(ToReviewPage);
    f.detectChanges();
    expect(f.nativeElement.textContent).toContain('The booking service cannot be reached');
    expect(f.nativeElement.textContent).not.toContain('all caught up');
    f.nativeElement.querySelector('app-unavailable button').click();
    f.detectChanges();
    expect(f.nativeElement.textContent).toContain('all caught up');
  });

  it('blocked page: an outage is not a suspension', async () => {
    TestBed.configureTestingModule({ providers: [
      provideRouter([]), { provide: AuthService, useValue: {} }, { provide: AppealsApi, useValue: {} },
      { provide: CurrentUserStore, useValue: { user: signal(null), load: () => Promise.reject(down) } },
    ] });
    const f = TestBed.createComponent(AccountBlockedPage);
    f.detectChanges();
    await new Promise((r) => setTimeout(r));
    f.detectChanges();
    expect(f.nativeElement.textContent).toContain('Account status unavailable');
    expect(f.nativeElement.textContent).not.toContain('Your account is suspended');
  });

  it('profile guard: opens the unavailable page and keeps the address that was asked for', async () => {
    TestBed.configureTestingModule({ providers: [
      provideRouter([]), { provide: CurrentUserStore, useValue: { load: () => Promise.reject(down) } },
    ] });
    const result = await TestBed.runInInjectionContext(() =>
      profileGuard(null!, { url: '/app/account/guide' } as RouterStateSnapshot)) as RedirectCommand;
    expect(TestBed.inject(Router).serializeUrl(result.redirectTo)).toBe('/app/account/unavailable?from=%2Fapp%2Faccount%2Fguide');
    expect(result.navigationBehaviorOptions?.skipLocationChange).toBe(true);
  });
});
