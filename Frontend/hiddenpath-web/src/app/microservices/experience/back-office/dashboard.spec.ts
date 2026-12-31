import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { ToastService } from '@shared/ui/toast.service';
import { EXPERIENCE_MENU } from '../menu';
import { AdminDashboardPage } from './dashboard.page';

const EXP = 'http://localhost:8888/experience-service/api/experiences';
const NOTIF = 'http://localhost:8888/notification-service/api/notifications';
const COUNTS: Record<string, number> = { DRAFT: 4, PENDING_REVIEW: 2, PUBLISHED: 12, REJECTED: 3, ARCHIVED: 0 };
const JARGON = /outbox|circuit|breaker|rabbitmq|replica|correlation|CLOSED|OPEN|EXPERIENCE_|-service/;

interface Setup { failed?: number; pending?: number; age?: number; reputation?: string; reputationFailed?: number; guides?: number; connected?: boolean; faults?: unknown[]; down?: string[] }

describe('AdminDashboardPage', () => {
  let http: HttpTestingController;
  const toast = { success: vi.fn(), error: vi.fn() };

  beforeEach(() => {
    toast.success.mockReset();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: ToastService, useValue: toast }],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function answer(s: Setup = {}): void {
    const reply = (key: string, url: string, body: object) => {
      const req = http.expectOne(url);
      if (s.down?.includes(key)) { req.flush({}, { status: 503, statusText: 'Unavailable' }); } else { req.flush(body); }
    };
    for (const [status, totalElements] of Object.entries(COUNTS)) {
      const req = http.expectOne((r) => r.url === EXP && r.params.get('status') === status);
      if (s.down?.includes(status)) { req.flush({}, { status: 503, statusText: 'Unavailable' }); continue; }
      req.flush({ content: status === 'PENDING_REVIEW' ? [{ id: 'e1', title: 'Olive harvest', city: 'Siliana' }] : [], totalElements });
    }
    reply('outbox', `${EXP}/outbox/stats`, { pending: s.pending ?? 0, sent: 15, failed: s.failed ?? 0, oldestPendingAt: null, oldestPendingAgeSeconds: s.age ?? 0 });
    reply('resilience', `${EXP}/resilience/state`, {
      chaosEnabled: false, activeFaults: s.faults ?? [],
      circuitBreakers: [
        { service: 'guide-service', state: 'CLOSED', failureRate: -1, bufferedCalls: 0, failedCalls: 0, notPermittedCalls: 0 },
        { service: 'user-reputation-service', state: s.reputation ?? 'CLOSED', failureRate: -1, bufferedCalls: 4, failedCalls: s.reputationFailed ?? 0, notPermittedCalls: 0 },
      ],
      availableInstances: { 'guide-service': s.guides ?? 1, 'user-reputation-service': 2 },
    });
    reply('stats', `${NOTIF}/admin/stats`, {
      total: 40, unread: 10,
      byType: [{ type: 'EXPERIENCE_REJECTED', total: 10, unread: 5 }, { type: 'EXPERIENCE_PUBLISHED', total: 28, unread: 5 }, { type: 'NEW_TYPE', total: 2, unread: 0 }],
      replica: { instance: 'abc', liveConnections: 1, pushedLive: 1, consumers: [{ name: 'experience-events', connected: s.connected ?? true }] },
    });
  }

  function create(s: Setup = {}): ComponentFixture<AdminDashboardPage> {
    const fixture = TestBed.createComponent(AdminDashboardPage);
    fixture.detectChanges();
    answer(s);
    fixture.detectChanges();
    return fixture;
  }

  const text = (f: ComponentFixture<unknown>, selector: string) =>
    (f.nativeElement as HTMLElement).querySelector(selector)?.textContent?.trim() ?? '';
  const texts = (f: ComponentFixture<unknown>, selector: string) =>
    Array.from((f.nativeElement as HTMLElement).querySelectorAll(selector)).map((e) => e.textContent?.trim());

  it('says everything is working, with the key figures and what is waiting', () => {
    const fixture = create();

    expect(text(fixture, '.db-headline')).toBe('Everything is working');
    expect(texts(fixture, '.db-value')).toEqual(['2', '12', '3', '40']);
    expect(fixture.nativeElement.textContent).toContain('Olive harvest');
    expect(fixture.nativeElement.textContent).toContain('75% have been read, 10 still unread.');
  });

  it('uses no technical term, even when everything is failing', () => {
    expect(create().nativeElement.textContent).not.toMatch(JARGON);
    expect(create({ failed: 2, reputation: 'OPEN', connected: false, faults: [{}] }).nativeElement.textContent).not.toMatch(JARGON);
  });

  it('explains the consequence of a service that does not respond', () => {
    const fixture = create({ reputation: 'OPEN' });

    expect(text(fixture, '.db-headline')).toBe('There is a problem');
    expect(text(fixture, '.db-banner')).toContain('Guides cannot submit an experience until ratings are back.');
  });

  it('says that a stopped service is stopped, even when nobody has called it yet', () => {
    const fixture = create({ guides: 0 });

    expect(texts(fixture, '.db-state')).toEqual(['Working', 'Stopped', 'Working', 'Working']);
    expect(text(fixture, '.db-headline')).toBe('Something needs attention');
    expect(text(fixture, '.db-banner')).toContain('The availability of guides cannot be checked for now.');
  });

  it('warns when half of the recent requests failed, not for a single failure nor once the service is back', () => {
    expect(texts(create({ reputationFailed: 2 }), '.db-state')[0]).toBe('Unstable');
    expect(texts(create({ reputationFailed: 1 }), '.db-state')[0]).toBe('Working');

    const back = create({ reputation: 'HALF_OPEN' });
    expect(texts(back, '.db-state')[0]).toBe('Recovering');
    expect(text(back, '.db-headline')).toBe('Everything is working');
  });

  it('warns only when messages have been waiting for more than a minute', () => {
    expect(text(create({ pending: 3, age: 5 }), '.db-headline')).toBe('Everything is working');

    const late = create({ pending: 3, age: 90 });
    expect(text(late, '.db-headline')).toBe('Something needs attention');
    expect(text(late, '.db-banner')).toContain('3 messages are waiting');
  });

  it('sends the failed messages again, then refreshes', () => {
    const fixture = create({ failed: 1 });
    expect(text(fixture, '.db-banner')).toContain('1 message was not sent');

    fixture.nativeElement.querySelector('.db-again').click();
    http.expectOne({ method: 'POST', url: `${EXP}/outbox/retry-failed` }).flush({ requeued: 1 });
    expect(toast.success).toHaveBeenCalledWith('1 message will be sent again');
    answer();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.db-again')).toBeNull();
    expect(text(fixture, '.db-headline')).toBe('Everything is working');
  });

  it('never shows 0 or "Working" for something that could not be read', () => {
    const fixture = create({ down: ['PUBLISHED', 'resilience', 'stats'] });

    expect(texts(fixture, '.db-value')).toEqual(['2', 'Unavailable', '3', 'Unavailable']);
    expect(text(fixture, '.db-headline')).toBe('Something needs attention');
    expect(texts(fixture, '.db-state')).toEqual(['Unknown', 'Unknown', 'Working', 'Unknown']);
  });

  it('is the entry of the administrator menu, in place of the technical console', () => {
    const links = EXPERIENCE_MENU.filter((m) => m.area === 'admin').map((m) => m.link);
    expect(links).toContain('/admin/experiences/dashboard');
    expect(links).not.toContain('/admin/experiences/operations');
  });
});
