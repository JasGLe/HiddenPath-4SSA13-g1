import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, Subject } from 'rxjs';
import { AuthService } from '@core/auth/auth.service';
import { ToastService } from '@shared/ui/toast.service';
import { CurrentUserStore } from '../data-access/current-user.store';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { UsersApi } from '../data-access/users.api';
import { BecomeGuidePage } from './become-guide.page';
import { ProfilePage } from './profile.page';

const toast = { success: vi.fn(), error: vi.fn() };
const auth = (role: string) => ({ hasRole: (r: string) => r === role, accountUrl: () => 'http://kc/account', refreshToken: () => Promise.resolve() });

describe('My profile', () => {
  const user = { id: 'u1', email: 'sara@example.com', firstName: 'Sara', lastName: 'Ben Ali', phone: null, country: 'Tunisia', avatarUrl: null,
    bio: null, status: 'ACTIVE', trustLevel: 'NEWCOMER', createdAt: '2026-12-01T10:00:00Z' };

  function render() {
    const current = signal<any>(user);
    const updateMe = vi.fn((b: object) => of({ ...user, ...b }));
    TestBed.configureTestingModule({ providers: [provideRouter([]),
      { provide: CurrentUserStore, useValue: { user: current, id: () => 'u1', set: (u: any) => current.set(u) } },
      { provide: AuthService, useValue: auth('traveler') }, { provide: UsersApi, useValue: { updateMe } }, { provide: ToastService, useValue: toast }] });
    const f = TestBed.createComponent(ProfilePage);
    document.body.append(f.nativeElement);
    f.detectChanges(); f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement, updateMe };
  }
  function type(el: HTMLElement, name: string, value: string) {
    const i = el.querySelector<HTMLInputElement>(`[formControlName=${name}]`)!;
    i.value = value; i.dispatchEvent(new Event('input'));
  }

  it('counts what is missing and opens the field of a missing stop', () => {
    const { el } = render();
    expect(el.querySelector('.lead')!.textContent).toBe('3 details are missing from your profile.');
    [...el.querySelectorAll<HTMLElement>('app-trail button')].find((b) => b.textContent!.includes('Bio'))!.click();
    expect(document.activeElement!.id).toBe('part-bio');
  });

  it('previews while typing, saves trimmed values and updates the trail', () => {
    const { f, el, updateMe } = render();
    type(el, 'bio', ' I love quiet villages. ');
    f.detectChanges();
    expect(el.querySelector('.card')!.textContent).toContain('I love quiet villages.');
    expect(updateMe).not.toHaveBeenCalled();
    el.querySelector<HTMLElement>('button[type=submit]')!.click();
    f.detectChanges(); f.detectChanges();
    expect(updateMe).toHaveBeenCalledWith(expect.objectContaining({ bio: 'I love quiet villages.', firstName: 'Sara' }));
    expect(el.querySelector('.lead')!.textContent).toBe('2 details are missing from your profile.');
    expect(el.textContent).not.toContain('unsaved changes');
  });

  it('locks the fields while saving, and keeps the text when the save fails', () => {
    const { f, el, updateMe } = render();
    const answer = new Subject<any>();
    updateMe.mockReturnValue(answer);
    const bio = el.querySelector<HTMLTextAreaElement>('[formControlName=bio]')!;
    type(el, 'bio', 'New bio'); f.detectChanges();
    el.querySelector<HTMLElement>('button[type=submit]')!.click(); f.detectChanges();
    expect(bio.disabled).toBe(true);
    answer.error(new Error('down')); f.detectChanges();
    expect(bio.disabled).toBe(false);
    expect(bio.value).toBe('New bio');
    expect(el.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(false);
  });

  it('does not save a blank name or a photo address that is not a link', () => {
    const { f, el } = render();
    const save = el.querySelector<HTMLButtonElement>('button[type=submit]')!;
    type(el, 'firstName', '  '); f.detectChanges();
    expect(save.disabled).toBe(true);
    type(el, 'firstName', 'Sara'); type(el, 'avatarUrl', 'my-photo.png'); f.detectChanges();
    expect(save.disabled).toBe(true);
    type(el, 'avatarUrl', 'https://example.com/me.png'); f.detectChanges();
    expect(save.disabled).toBe(false);
  });
});

describe('Become a guide', () => {
  const app = (status: string, adminNote: string | null = null) => ({ id: 'a', city: 'Tozeur', languages: 'French', motivation: 'The oasis', status, adminNote,
    createdAt: '2026-12-20T10:00:00Z', decidedAt: null });

  function render(last: object | null, role = 'traveler') {
    const apply = vi.fn(() => of(app('PENDING')));
    TestBed.configureTestingModule({ providers: [provideRouter([]), { provide: AuthService, useValue: auth(role) },
      { provide: GuideApplicationsApi, useValue: { mine: () => of(last), apply } }, { provide: ToastService, useValue: toast }] });
    const f = TestBed.createComponent(BecomeGuidePage);
    f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement, apply };
  }
  const states = (el: HTMLElement) => [...el.querySelectorAll('app-trail li')].map((l) => l.className);

  it('first visit: the form, and nothing sent while it is empty', () => {
    const { f, el, apply } = render(null);
    expect(states(el)).toEqual(['now', 'todo', 'todo']);
    expect(el.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(true);
    f.componentInstance.apply();
    expect(apply).not.toHaveBeenCalled();
  });

  it('waiting: shows what was sent and no form', () => {
    const { el } = render(app('PENDING'));
    expect(states(el)).toEqual(['done', 'now', 'todo']);
    expect(el.querySelector('dl')!.textContent).toContain('The oasis');
    expect(el.querySelector('form')).toBeNull();
  });

  it('not accepted: the note, and the old answers ready to send again', () => {
    const { f, el, apply } = render(app('REJECTED', 'Tell us more'));
    expect(states(el)).toEqual(['done', 'bad', 'todo']);
    expect(el.querySelector('.note')!.textContent).toContain('Tell us more');
    el.querySelector<HTMLElement>('button[type=submit]')!.click();
    expect(apply).toHaveBeenCalledWith({ city: 'Tozeur', languages: 'French', motivation: 'The oasis' });
    f.detectChanges();
    expect(states(el)).toEqual(['done', 'now', 'todo']);
  });

  it('guide: everything done, with links to the guide pages', () => {
    const { el } = render(null, 'guide');
    expect(states(el)).toEqual(['done', 'done', 'done']);
    expect(el.querySelector('a[href="/app/experiences/new"]')).not.toBeNull();
  });
});
