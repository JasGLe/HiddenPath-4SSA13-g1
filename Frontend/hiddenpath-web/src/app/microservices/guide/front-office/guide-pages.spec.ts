import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ToastService } from '@shared/ui/toast.service';
import { USER_REPUTATION_MENU } from '../../user-reputation/menu';
import { GuideApi } from '../data-access/guide.api';
import { GUIDE_MENU } from '../menu';
import { GuideAvailabilityPage } from './guide-availability.page';
import { GuideUnavailabilityPage } from './guide-unavailability.page';

const BASE = 'http://localhost:8888/guide-service/api/v1/guides';
const GUIDE = { id: 4, guideId: '11111111-1111-1111-1111-111111111111' };

describe('guide pages', () => {
  const toast = { success: vi.fn(), error: vi.fn() };
  let http: HttpTestingController;

  function open<T>(page: Type<T>) {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      GuideApi, { provide: ToastService, useValue: toast }] });
    http = TestBed.inject(HttpTestingController);
    const f = TestBed.createComponent(page);
    f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement, page: f.componentInstance as any };
  }
  const me = (body: object, status = 200) => http.expectOne(`${BASE}/me`)
    .flush(body, { status, statusText: String(status) });

  afterEach(() => http?.verify());

  it('says so when the guide service is down', () => {
    const { f, el } = open(GuideAvailabilityPage);
    me({}, 503);
    f.detectChanges();
    expect(el.textContent).toContain('The guide service cannot be reached');
    expect(el.querySelector('form')).toBeNull();
  });

  it('adds a slot to the own calendar, without asking for an id', () => {
    const { f, el, page } = open(GuideAvailabilityPage);
    me(GUIDE);
    f.detectChanges();
    expect(el.querySelector('a.back-link')!.getAttribute('href')).toBe('/app/guides');
    expect(el.querySelector('[formControlName=guideId]')).toBeNull();
    const slot = { startDateTime: '2027-01-10T09:00', endDateTime: '2027-01-10T12:00', status: 'AVAILABLE' };
    page.form.setValue(slot);
    page.submit();
    const req = http.expectOne(`${BASE}/4/availability/slots`);
    expect(req.request.body).toEqual(slot);
    req.flush({ id: 1, ...slot });
    page.checkForm.setValue({ start: '2027-01-10T10:00', end: '2027-01-10T11:00' });
    page.check();
    http.expectOne((r) => r.url === `${BASE}/4/availability/check`).flush({ available: true });
    f.detectChanges();
    expect(el.textContent).toContain('You are available for this period.');
  });

  it('lists the declared periods at once and declares a new one', () => {
    const { f, el, page } = open(GuideUnavailabilityPage);
    me(GUIDE);
    http.expectOne(`${BASE}/4/unavailability`).flush([]);
    f.detectChanges();
    expect(el.textContent).toContain('You have not declared any unavailability.');
    const period = { startDateTime: '2027-01-10T09:00', endDateTime: '2027-01-11T09:00' };
    page.form.setValue(period);
    page.submit();
    http.expectOne({ method: 'POST', url: `${BASE}/4/unavailability` }).flush({ id: 1, ...period });
    http.expectOne({ method: 'GET', url: `${BASE}/4/unavailability` }).flush([{ id: 1, ...period }]);
    f.detectChanges();
    expect(el.querySelectorAll('.period-card').length).toBe(1);
  });

  it('gives each menu entry a guide sees its own name', () => {
    http = undefined as any;
    expect(GUIDE_MENU.some((i) => i.label.includes('profile'))).toBe(false); // the only profile is in user-reputation
    const labels = [...USER_REPUTATION_MENU, ...GUIDE_MENU]
      .filter((i) => i.area === 'front' && (!i.roles || i.roles.includes('guide'))).map((i) => i.label);
    expect(new Set(labels).size).toBe(labels.length);
  });
});
