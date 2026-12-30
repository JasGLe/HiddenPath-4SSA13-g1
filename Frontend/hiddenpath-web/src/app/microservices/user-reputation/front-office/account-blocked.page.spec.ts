import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { Router } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '@core/auth/auth.service';
import { ToastService } from '@shared/ui/toast.service';
import { AppealsApi } from '../data-access/appeals.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { AccountBlockedPage } from './account-blocked.page';

describe('AccountBlockedPage appeals', () => {
  const pending = { id: 'x', message: 'Not me', status: 'PENDING', adminNote: null, createdAt: '2026-12-30T10:00:00Z' };
  const submit = vi.fn(() => of(pending));
  const navigateByUrl = vi.fn();

  async function render(status: string, appeal: object | null) {
    TestBed.configureTestingModule({ providers: [
      { provide: AuthService, useValue: { logout: vi.fn() } },
      { provide: ToastService, useValue: { success: vi.fn() } },
      { provide: Router, useValue: { navigateByUrl } },
      { provide: AppealsApi, useValue: { mine: () => of(appeal), submit } },
      { provide: CurrentUserStore, useValue: { user: signal({ status }), load: () => Promise.resolve(status === 'ACTIVE' ? 'ok' : 'blocked') } },
    ] });
    const f = TestBed.createComponent(AccountBlockedPage);
    f.detectChanges();
    await new Promise((r) => setTimeout(r)); // lets load() settle
    f.detectChanges();
    return f;
  }

  it('a suspended user sends an appeal, then sees it waiting instead of the form', async () => {
    const f = await render('SUSPENDED', null);
    f.componentInstance['message'] = ' Not me ';
    f.componentInstance.send();
    f.detectChanges();
    expect(submit).toHaveBeenCalledWith('Not me');
    expect(f.nativeElement.querySelector('.appeal').textContent).toContain('Not me');
    expect(f.nativeElement.querySelector('.send')).toBeNull();
  });

  it('a rejected appeal shows the note and lets the user appeal again', async () => {
    const el = (await render('SUSPENDED', { ...pending, status: 'REJECTED', adminNote: 'Three reports' })).nativeElement;
    expect(el.textContent).toContain('Three reports');
    expect(el.querySelector('.send')).not.toBeNull();
  });

  it('a banned user cannot appeal, a reactivated one leaves the page', async () => {
    expect((await render('BANNED', null)).nativeElement.querySelector('.send')).toBeNull();
    TestBed.resetTestingModule();
    await render('ACTIVE', null);
    expect(navigateByUrl).toHaveBeenCalledWith('/app/account/profile');
  });
});
