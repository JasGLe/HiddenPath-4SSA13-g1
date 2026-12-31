import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ExperiencesApi } from './experiences.api';
import { NotificationsApi } from './notifications.api';
import { ExperienceImagesApi } from './images.api';
import { experienceErrorMessage } from '../security/experience-errors.interceptor';

const EXP = 'http://localhost:8888/experience-service/api/experiences';
const NOTIF = 'http://localhost:8888/notification-service/api/notifications';

describe('experience APIs through the gateway', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('searches with only the filters that are set', () => {
    TestBed.inject(ExperiencesApi).search({ city: 'Tabarka', q: '', minPrice: null, status: 'PUBLISHED', page: 0, size: 12 }).subscribe();
    const req = http.expectOne((r) => r.url === EXP);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('city')).toBe('Tabarka');
    expect(req.request.params.get('status')).toBe('PUBLISHED');
    expect(req.request.params.has('q')).toBe(false);
    expect(req.request.params.has('minPrice')).toBe(false);
    req.flush({ content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 });
  });

  it('creates without sending any guideId (taken from the JWT by the backend)', () => {
    const body = { title: 'Kayak a Tabarka', description: 'x'.repeat(40), price: 50, durationMinutes: 90, maxParticipants: 6, city: 'Tabarka', categoryId: 'c1' };
    TestBed.inject(ExperiencesApi).create(body).subscribe();
    const req = http.expectOne(EXP);
    expect(req.request.method).toBe('POST');
    expect('guideId' in req.request.body).toBe(false);
    req.flush({ id: 'e1', ...body });
  });

  it('updates with PUT and no guideId', () => {
    TestBed.inject(ExperiencesApi).update('e1', { title: 'abcde', description: 'd', price: 1, durationMinutes: 1, maxParticipants: 1, city: 'c', categoryId: 'k' }).subscribe();
    const req = http.expectOne(`${EXP}/e1`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body.guideId).toBeUndefined();
    req.flush({});
  });

  it('lists my experiences on /mine', () => {
    TestBed.inject(ExperiencesApi).mine({ size: 100 }).subscribe();
    const req = http.expectOne((r) => r.url === `${EXP}/mine`);
    expect(req.request.params.get('size')).toBe('100');
    req.flush({ content: [] });
  });

  it('submits, reads reputation and booking readiness', () => {
    const api = TestBed.inject(ExperiencesApi);
    api.submit('e1').subscribe((r) => expect(r.status).toBe('PENDING_REVIEW'));
    http.expectOne({ method: 'POST', url: `${EXP}/e1/submit` }).flush({ experienceId: 'e1', status: 'PENDING_REVIEW', message: 'ok' });

    api.guideReputation('e1').subscribe();
    http.expectOne(`${EXP}/e1/guide-reputation`).flush({});

    api.bookingReadiness('e1', '2027-01-01T10:00:00', '2027-01-01T12:00:00').subscribe();
    const req = http.expectOne((r) => r.url === `${EXP}/e1/booking-readiness`);
    expect(req.request.params.get('start')).toBe('2027-01-01T10:00:00');
    req.flush({ bookable: true, reason: 'Reservable' });
  });

  it('manages images', () => {
    const api = TestBed.inject(ExperienceImagesApi);
    api.create('e1', { url: 'data:image/jpeg;base64,AAAA', cover: true }).subscribe();
    http.expectOne({ method: 'POST', url: `${EXP}/e1/images` }).flush({});
    api.upload('e1', new File(['jpeg'], 'photo.jpg', { type: 'image/jpeg' }), false).subscribe();
    const upload = http.expectOne((r) => r.method === 'POST' && r.url === `${EXP}/e1/images/upload`);
    expect((upload.request.body as FormData).get('file')).toBeInstanceOf(File);
    expect(upload.request.params.get('cover')).toBe('false');
    upload.flush({});
    api.delete('e1', 'i1').subscribe();
    http.expectOne({ method: 'DELETE', url: `${EXP}/e1/images/i1` }).flush(null);
  });

  it('reads my notifications through the gateway only', () => {
    const api = TestBed.inject(NotificationsApi);
    api.mine({ page: 1, size: 10, isRead: false }).subscribe((p) => expect(p.total).toBe(3));
    const req = http.expectOne((r) => r.url === `${NOTIF}/mine`);
    expect(req.request.params.get('isRead')).toBe('false');
    expect(req.request.params.get('page')).toBe('1');
    req.flush({ items: [], page: 1, size: 10, total: 3, totalPages: 1 });

    api.unreadCount().subscribe((c) => expect(c.count).toBe(2));
    http.expectOne(`${NOTIF}/unread-count`).flush({ count: 2 });

    api.markRead('n1').subscribe();
    http.expectOne({ method: 'PATCH', url: `${NOTIF}/n1/read` }).flush({});

    api.readAll().subscribe();
    http.expectOne({ method: 'POST', url: `${NOTIF}/read-all` }).flush({ updated: 2 });
  });

  it('turns 401/403/404/503 into clear messages', () => {
    const err = (status: number, error: unknown = null) => new HttpErrorResponse({ status, error });
    expect(experienceErrorMessage(err(401))).toContain('log in');
    expect(experienceErrorMessage(err(403))).toContain('owner');
    expect(experienceErrorMessage(err(404))).toContain('does not exist');
    const notifications404 = new HttpErrorResponse({ status: 404, url: 'http://localhost:8888/notification-service/api/notifications/mine' });
    expect(experienceErrorMessage(notifications404)).toBe('Notifications are unavailable for now. Please try again later.');
    expect(experienceErrorMessage(err(503, { message: 'Service guide-service indisponible' }))).toContain('guide-service');
    expect(experienceErrorMessage(err(409, { message: 'conflict!' }))).toBe('conflict!');
  });
});
