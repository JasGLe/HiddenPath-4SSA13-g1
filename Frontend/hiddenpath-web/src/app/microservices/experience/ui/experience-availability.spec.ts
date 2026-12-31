import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { Experience } from '../data-access/models';
import { ExperienceSession } from '../data-access/session';
import { ExperienceAvailability } from './experience-availability';

const EXP = 'http://localhost:8888/experience-service/api/experiences';

describe('ExperienceAvailability', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]),
        { provide: ExperienceSession, useValue: { isGuide: () => true } }],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function create(canManage = false) {
    const fixture = TestBed.createComponent(ExperienceAvailability);
    fixture.componentRef.setInput('experience', { id: 'e1', status: 'PUBLISHED', durationMinutes: 90 } as Experience);
    fixture.componentRef.setInput('canManage', canManage);
    fixture.detectChanges();
    return fixture;
  }

  it('asks the traveler for a start only and computes the end from the duration', () => {
    const fixture = create();
    expect(fixture.nativeElement.querySelectorAll('input').length).toBe(1);
    expect(fixture.nativeElement.textContent).not.toContain('id');
    fixture.componentInstance.start.setValue('2099-01-01T23:00');
    fixture.detectChanges();
    // through the real button: the page must not be reloaded by a native form submit
    fixture.nativeElement.querySelector('form button[type=submit]').click();
    const req = http.expectOne((r) => r.url === `${EXP}/e1/booking-readiness`);
    expect(req.request.params.get('start')).toBe('2099-01-01T23:00:00');
    expect(req.request.params.get('end')).toBe('2099-01-02T00:30:00');
    req.flush({ bookable: false, guideAvailable: false, reason: 'x' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('The guide is not available at this time.');
    fixture.componentInstance.start.setValue('2099-01-03T10:00');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('not available');
  });

  it('refuses a past date', () => {
    const page = create().componentInstance;
    page.start.setValue('2020-01-01T10:00');
    page.check();
    expect(page.start.hasError('past')).toBe(true);
  });

  it('explains when the guide has no calendar or when it cannot be reached', () => {
    const check = (status: number) => {
      const fixture = create();
      fixture.componentInstance.start.setValue('2099-01-01T10:00');
      fixture.componentInstance.check();
      http.expectOne((r) => r.url === `${EXP}/e1/booking-readiness`).flush({}, { status, statusText: 'Error' });
      fixture.detectChanges();
      return fixture.nativeElement.textContent as string;
    };
    expect(check(409)).toContain('has not opened a calendar yet');
    expect(check(503)).toContain('cannot be checked right now');
  });

  it('links the guide to their own calendar instead of a list to choose from', () => {
    const fixture = create(true);
    expect(fixture.nativeElement.querySelector('mat-select')).toBeNull();
    expect(fixture.nativeElement.querySelector('a').getAttribute('href')).toBe('/app/guides/availability');
  });
});
