import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from '@core/auth/auth.service';
import { provideMenu } from '@core/layout/menu';
import { AdminHomePage } from './admin-home';
import { FrontHomePage } from './front-home';
import { HomeApi } from './home.api';

const down = () => throwError(() => new HttpErrorResponse({ status: 503 }));

describe('home pages', () => {
  function admin(api: object) {
    TestBed.configureTestingModule({ providers: [
      provideRouter([]), { provide: HomeApi, useValue: api },
      provideMenu([{ area: 'admin', group: 'Users & reputation', label: 'Users', icon: 'group', link: '/admin/reputation/users' },
        { area: 'admin', group: 'Experiences', label: 'Moderation', icon: 'fact_check', link: '/admin/experiences' }]),
    ] });
    const f = TestBed.createComponent(AdminHomePage);
    f.detectChanges();
    return f.nativeElement as HTMLElement;
  }
  const counts = { userCount: () => of(8), pendingReports: () => of(3), pendingApplications: () => of(1), pendingAppeals: () => of(0) };

  it('admin: adds up what is waiting', () => {
    const el = admin({ ...counts, experienceCount: () => of(2) });
    expect(el.querySelector('.lead')!.textContent).toBe('6 items are waiting for a decision.');
    expect(el.querySelectorAll('.stop.waiting').length).toBe(3);
    expect(el.textContent).toContain('8 people have a profile.');
  });

  it('admin: one service down leaves the other area working', () => {
    const el = admin({ ...counts, experienceCount: down });
    expect(el.querySelector('.lead')!.textContent).toContain('4 items are waiting for a decision. Some of the work');
    expect(el.textContent).toContain('Experiences unavailable');
    expect(el.textContent).toContain('8 people have a profile.');
  });

  function front(role: string, api: object) {
    TestBed.configureTestingModule({ providers: [
      provideRouter([]),
      { provide: AuthService, useValue: { displayName: () => 'Sara Ben Ali', hasRole: (r: string) => r === role } },
      { provide: HomeApi, useValue: { published: () => of([]), unread: () => of(2), application: () => of({ status: 'PENDING' }), me: () => of({ id: 'u1' }), ...api } },
    ] });
    const f = TestBed.createComponent(FrontHomePage);
    f.detectChanges();
    return f;
  }

  it('traveler: unread count, application state, and a search that opens the list', () => {
    const f = front('traveler', {});
    expect(f.nativeElement.textContent).toContain('2 unread');
    expect(f.nativeElement.textContent).toContain('Your application is being reviewed');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    f.componentInstance['city'] = ' Tunis ';
    f.componentInstance.search();
    expect(navigate).toHaveBeenCalledWith(['/app/experiences'], { queryParams: { q: null, city: 'Tunis' } });
  });

  it('guide: rating and number of experiences; no profile yet asks for one', () => {
    const guide = { myExperienceCount: (s: string) => of(s === 'DRAFT' ? 1 : 3), reputation: () => of({ averageRating: 4.6, totalReviews: 12 }) };
    const text = front('guide', guide).nativeElement.textContent;
    expect(text).toContain('3 published, 1 draft');
    expect(text).toContain('4.6 out of 5 from 12 reviews');
    TestBed.resetTestingModule();
    const missing = front('guide', { ...guide, me: () => throwError(() => new HttpErrorResponse({ status: 404 })) });
    missing.detectChanges();
    expect(missing.nativeElement.textContent).toContain('Complete your profile');
  });
});
