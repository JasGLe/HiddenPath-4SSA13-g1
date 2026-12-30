import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { EXPERIENCE_SILENT } from '../security/experience-errors.interceptor';
import { ExperienceInsightsApi } from './insights.api';
import { NotificationsApi } from './notifications.api';
import { OperationsApi } from './operations.api';

const EXP = 'http://localhost:8888/experience-service/api/experiences';
const NOTIF = 'http://localhost:8888/notification-service/api/notifications';

describe('insights, operations and preferences APIs through the gateway', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('runs the moderation check with a POST that carries no body field', () => {
    TestBed.inject(ExperienceInsightsApi).validatePreview('e1').subscribe();
    const req = http.expectOne({ method: 'POST', url: `${EXP}/e1/validate-preview` });
    expect(req.request.body).toEqual({});
    req.flush({});
  });

  it('reads report, score, price and history silently (the page shows these errors itself)', () => {
    const api = TestBed.inject(ExperienceInsightsApi);
    api.validationReport('e1').subscribe({ error: () => undefined });
    api.qualityScore('e1').subscribe();
    api.priceSuggestion('e1').subscribe();
    api.timeline('e1').subscribe();
    api.overview('e1').subscribe();
    for (const path of ['validation-report', 'quality-score', 'price-suggestion', 'timeline', 'overview']) {
      const req = http.expectOne({ method: 'GET', url: `${EXP}/e1/${path}` });
      expect(req.request.headers.has(EXPERIENCE_SILENT)).toBe(true);
      req.flush(path === 'timeline' ? [] : {});
    }
  });

  it('calls the administrator endpoints of the outbox, the breakers and the trace', () => {
    const api = TestBed.inject(OperationsApi);
    api.outboxStats().subscribe();
    api.retryFailed().subscribe();
    api.resilienceState().subscribe();
    api.injectFault({ service: 'guide-service', mode: 'FAILURE', durationSeconds: 30 }).subscribe();
    api.clearFaults().subscribe();
    api.trace('67aef27d-dcb0-4936-af9b-0381f50590b4').subscribe();
    api.notificationStats().subscribe();

    http.expectOne({ method: 'GET', url: `${EXP}/outbox/stats` }).flush({});
    http.expectOne({ method: 'POST', url: `${EXP}/outbox/retry-failed` }).flush({ requeued: 0 });
    http.expectOne({ method: 'GET', url: `${EXP}/resilience/state` }).flush({});
    const fault = http.expectOne({ method: 'POST', url: `${EXP}/chaos` });
    expect(fault.request.body).toEqual({ service: 'guide-service', mode: 'FAILURE', durationSeconds: 30 });
    fault.flush({});
    http.expectOne({ method: 'DELETE', url: `${EXP}/chaos` }).flush(null);
    http.expectOne({ method: 'GET', url: `${EXP}/trace/67aef27d-dcb0-4936-af9b-0381f50590b4` }).flush({});
    http.expectOne({ method: 'GET', url: `${NOTIF}/admin/stats` }).flush({});
  });

  it('asks the inbox in a language and replaces the preferences with a PUT', () => {
    const api = TestBed.inject(NotificationsApi);
    api.mine({ page: 0, size: 10, lang: 'en', isRead: null }).subscribe();
    const mine = http.expectOne((r) => r.url === `${NOTIF}/mine`);
    expect(mine.request.params.get('lang')).toBe('en');
    expect(mine.request.params.has('isRead')).toBe(false);
    mine.flush({ items: [], page: 0, size: 10, total: 0, totalPages: 0 });

    api.preferences().subscribe();
    http.expectOne({ method: 'GET', url: `${NOTIF}/preferences` }).flush({});
    api.savePreferences('fr', ['EXPERIENCE_SUBMITTED']).subscribe();
    const put = http.expectOne({ method: 'PUT', url: `${NOTIF}/preferences` });
    expect(put.request.body).toEqual({ language: 'fr', mutedTypes: ['EXPERIENCE_SUBMITTED'] });
    put.flush({});
  });
});
