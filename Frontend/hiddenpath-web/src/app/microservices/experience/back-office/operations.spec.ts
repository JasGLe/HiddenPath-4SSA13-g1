import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ToastService } from '@shared/ui/toast.service';
import { OutboxStats, ResilienceState } from '../data-access/insights.models';
import { OperationsPage } from './operations.page';

const EXP = 'http://localhost:8888/experience-service/api/experiences';
const NOTIF = 'http://localhost:8888/notification-service/api/notifications';
const CORRELATION = '67aef27d-dcb0-4936-af9b-0381f50590b4';

const STATS = {
  total: 49, unread: 22, byType: [{ type: 'EXPERIENCE_REJECTED', total: 6, unread: 6 }],
  replica: { instance: 'notification-service:abc:8080', liveConnections: 2, pushedLive: 4, consumers: [{ name: 'experience-events', connected: true }] },
};

function resilience(extra: Partial<ResilienceState> = {}): ResilienceState {
  return {
    chaosEnabled: true, activeFaults: [],
    circuitBreakers: [
      { service: 'guide-service', state: 'CLOSED', failureRate: -1, bufferedCalls: 0, failedCalls: 0, notPermittedCalls: 0 },
      { service: 'user-reputation-service', state: 'OPEN', failureRate: 100, bufferedCalls: 2, failedCalls: 2, notPermittedCalls: 4 },
    ],
    ...extra,
  };
}

describe('OperationsPage', () => {
  let http: HttpTestingController;
  const toast = { success: vi.fn(), error: vi.fn() };

  beforeEach(() => {
    toast.success.mockReset();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: ToastService, useValue: toast }],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function flushAll(outbox: OutboxStats, state: ResilienceState) {
    http.expectOne(`${EXP}/outbox/stats`).flush(outbox);
    http.expectOne(`${EXP}/resilience/state`).flush(state);
    http.expectOne(`${NOTIF}/admin/stats`).flush(STATS);
  }

  function create(outbox: Partial<OutboxStats> = {}, state = resilience()): ComponentFixture<OperationsPage> {
    const fixture = TestBed.createComponent(OperationsPage);
    fixture.detectChanges();
    flushAll({ pending: 0, sent: 15, failed: 0, oldestPendingAt: null, oldestPendingAgeSeconds: 0, ...outbox }, state);
    fixture.detectChanges();
    return fixture;
  }

  it('shows the outbox, the state of each circuit breaker and the notification statistics', () => {
    const el: HTMLElement = create({ pending: 3, oldestPendingAgeSeconds: 42 }).nativeElement;

    expect(el.querySelector('.op-warn')?.textContent).toContain('3');
    expect(el.textContent).toContain('42 s');
    const rows = Array.from(el.querySelectorAll('tbody tr')).map((r) => r.textContent ?? '');
    expect(rows[0]).toContain('n/a');
    expect(rows[1]).toContain('100 %');
    expect(el.querySelector('tbody .op-OPEN')?.textContent).toBe('OPEN');
    expect(el.textContent).toContain('notification-service:abc:8080');
    expect(el.textContent).toContain('EXPERIENCE_REJECTED');
  });

  it('retries the failed events only when there are some, then refreshes the figures', () => {
    const fixture = create({ failed: 2 });
    const retry = () => Array.from<HTMLButtonElement>(fixture.nativeElement.querySelectorAll('button')).find((b) => b.textContent?.includes('Retry failed'))!;
    expect(retry().disabled).toBe(false);

    retry().click();
    http.expectOne({ method: 'POST', url: `${EXP}/outbox/retry-failed` }).flush({ requeued: 2 });
    expect(toast.success).toHaveBeenCalledWith('2 event(s) put back in the queue');
    flushAll({ pending: 2, sent: 15, failed: 0, oldestPendingAt: null, oldestPendingAgeSeconds: 1 }, resilience());
    fixture.detectChanges();

    expect(retry().disabled).toBe(true);
  });

  it('injects a latency with its duration, a failure without latency, and removes the faults', () => {
    const page = create().componentInstance;

    page.inject();
    const latency = http.expectOne({ method: 'POST', url: `${EXP}/chaos` });
    expect(latency.request.body).toEqual({ service: 'user-reputation-service', mode: 'LATENCY', latencyMs: 5000, durationSeconds: 60 });
    latency.flush({ service: 'user-reputation-service', mode: 'LATENCY', latencyMs: 5000, until: '2026-12-30T10:01:00Z' });
    http.expectOne(`${EXP}/resilience/state`).flush(resilience());

    page.fault.patchValue({ service: 'guide-service', mode: 'FAILURE', durationSeconds: 30 });
    page.inject();
    const failure = http.expectOne({ method: 'POST', url: `${EXP}/chaos` });
    expect(failure.request.body).toEqual({ service: 'guide-service', mode: 'FAILURE', durationSeconds: 30 });
    failure.flush({ service: 'guide-service', mode: 'FAILURE', latencyMs: 0, until: '2026-12-30T10:01:00Z' });
    http.expectOne(`${EXP}/resilience/state`).flush(resilience());

    page.clearFaults();
    http.expectOne({ method: 'DELETE', url: `${EXP}/chaos` }).flush(null);
    http.expectOne(`${EXP}/resilience/state`).flush(resilience());
    expect(toast.success).toHaveBeenLastCalledWith('Simulated failures removed');
  });

  it('does not send an out-of-range fault and hides the form when chaos is disabled', () => {
    const fixture = create({}, resilience({ chaosEnabled: false }));
    const page = fixture.componentInstance;

    expect(fixture.nativeElement.textContent).toContain('CHAOS_ENABLED=true');
    expect(fixture.nativeElement.querySelector('mat-select')).toBeNull();
    page.fault.patchValue({ durationSeconds: 601 });
    page.inject();
    http.expectNone(`${EXP}/chaos`);
  });

  it('searches the trace at once when the page is opened with ?correlation=', () => {
    const fixture = TestBed.createComponent(OperationsPage);
    fixture.componentRef.setInput('correlation', CORRELATION);
    fixture.detectChanges();
    flushAll({ pending: 0, sent: 1, failed: 0, oldestPendingAt: null, oldestPendingAgeSeconds: 0 }, resilience());

    http.expectOne(`${EXP}/trace/${CORRELATION}`).flush({ correlationId: CORRELATION, stepCount: 0, durationMs: 0, steps: [] });
    expect(fixture.componentInstance.lookup.getRawValue().correlationId).toBe(CORRELATION);
  });

  it('refuses a correlation id that is not a UUID without calling the server', () => {
    const page = create().componentInstance;

    page.lookup.setValue({ correlationId: 'abc' });
    page.findTrace();

    expect(page.lookup.controls.correlationId.hasError('pattern')).toBe(true);
    http.expectNone((r) => r.url.includes('/trace/'));
  });

  it('shows the steps of a trace, or a message when none exists', () => {
    const fixture = create();
    const page = fixture.componentInstance;
    page.lookup.setValue({ correlationId: CORRELATION });

    page.findTrace();
    http.expectOne(`${EXP}/trace/${CORRELATION}`).flush({
      correlationId: CORRELATION, stepCount: 2, durationMs: 840,
      steps: [
        { at: '2026-12-30T10:00:00.000Z', step: 'STATUS_CHANGED', detail: 'DRAFT to PENDING_REVIEW', actor: 'guide1' },
        { at: '2026-12-30T10:00:00.840Z', step: 'EVENT_SENT', detail: 'experience.submitted', actor: null },
      ],
    });
    fixture.detectChanges();
    expect(Array.from(fixture.nativeElement.querySelectorAll('.op-step')).map((s) => (s as HTMLElement).textContent)).toEqual(['STATUS_CHANGED', 'EVENT_SENT']);
    expect(fixture.nativeElement.textContent).toContain('2 step(s) in 840 ms');

    page.findTrace();
    http.expectOne(`${EXP}/trace/${CORRELATION}`).flush({ message: 'none' }, { status: 404, statusText: 'Not Found' });
    expect(page.trace()).toBeNull();
    expect(page.traceMessage()).toBe('No trace for this correlation id.');
  });
});
