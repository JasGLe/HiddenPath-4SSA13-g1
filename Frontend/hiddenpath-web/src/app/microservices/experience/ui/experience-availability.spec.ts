import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ToastService } from '@shared/ui/toast.service';
import { Experience } from '../data-access/models';
import { ExperienceAvailability } from './experience-availability';

const EXP = 'http://localhost:8888/experience-service/api/experiences';

describe('ExperienceAvailability', () => {
  let http: HttpTestingController;
  const toast = { success: vi.fn(), error: vi.fn() };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: ToastService, useValue: toast }],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function create(guideProfileId: number | null, canManage = false) {
    const fixture = TestBed.createComponent(ExperienceAvailability);
    fixture.componentRef.setInput('experience', { id: 'e1', status: 'PUBLISHED', durationMinutes: 90, guideProfileId } as Experience);
    fixture.componentRef.setInput('canManage', canManage);
    fixture.detectChanges();
    return fixture;
  }

  it('asks the traveler for a start only and computes the end from the duration', () => {
    const fixture = create(7);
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
    const page = create(7).componentInstance;
    page.start.setValue('2020-01-01T10:00');
    page.check();
    expect(page.start.hasError('past')).toBe(true);
  });

  it('explains when no calendar is connected or when it cannot be reached', () => {
    const none = create(null);
    expect(none.nativeElement.textContent).toContain('has not shared a calendar');
    expect(none.nativeElement.querySelector('input')).toBeNull();

    const down = create(7);
    down.componentInstance.start.setValue('2099-01-01T10:00');
    down.componentInstance.check();
    http.expectOne((r) => r.url === `${EXP}/e1/booking-readiness`).flush({}, { status: 503, statusText: 'Down' });
    down.detectChanges();
    expect(down.nativeElement.textContent).toContain('cannot be checked right now');
  });

  it('lets the guide connect a calendar from the list', () => {
    const fixture = create(null, true);
    http.expectOne(`${EXP}/guide-profiles`).flush([{ id: 7, label: 'Kayak guide' }]);
    fixture.detectChanges();
    const linked = vi.fn();
    fixture.componentInstance.linked.subscribe(linked);
    fixture.componentInstance.profile.setValue(7);
    fixture.componentInstance.link();
    const req = http.expectOne({ method: 'PUT', url: `${EXP}/e1/guide-profile` });
    expect(req.request.body).toEqual({ guideProfileId: 7 });
    req.flush({ id: 'e1', guideProfileId: 7 });
    expect(linked).toHaveBeenCalledWith({ id: 'e1', guideProfileId: 7 });
    expect(toast.success).toHaveBeenCalledWith('Calendar connected');
  });

  it('offers a retry when the profiles are unavailable', () => {
    const fixture = create(null, true);
    http.expectOne(`${EXP}/guide-profiles`).flush({}, { status: 503, statusText: 'Down' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('unavailable for now');
    fixture.nativeElement.querySelector('button').click();
    http.expectOne(`${EXP}/guide-profiles`).flush([]);
  });
});
