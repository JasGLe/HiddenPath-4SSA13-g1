import { HttpClient, HttpContext, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { ToastService } from '@shared/ui/toast.service';
import { errorInterceptor } from './error.interceptor';
import { pageShowsOutage, pausedRetryInterceptor, RETRY_WHEN_PAUSED } from './outage';

const PAUSED = { reason: "Circuit ouvert : trop d'échecs récents, les appels sont suspendus quelques secondes" };
const DOWN = { reason: 'Réponse en erreur du service', message: 'Down' };
const UNAVAILABLE = { status: 503, statusText: 'Service Unavailable' };

describe('outages', () => {
  const toast = { error: vi.fn() };
  let http: HttpClient;
  let backend: HttpTestingController;

  beforeEach(() => {
    vi.useFakeTimers();
    toast.error.mockClear();
    TestBed.configureTestingModule({ providers: [
      provideHttpClient(withInterceptors([errorInterceptor, pausedRetryInterceptor])), provideHttpClientTesting(),
      { provide: ToastService, useValue: toast }, { provide: Router, useValue: {} },
    ] });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });
  afterEach(() => { backend.verify(); vi.useRealTimers(); });

  it('sends a GET refused by the open circuit breaker again, without a message', () => {
    const next = vi.fn();
    http.get('/users').subscribe(next);
    backend.expectOne('/users').flush(PAUSED, UNAVAILABLE);
    vi.advanceTimersByTime(500);
    backend.expectOne('/users').flush('ok');
    expect(next).toHaveBeenCalledWith('ok');
    expect(toast.error).not.toHaveBeenCalled();
  });

  it('gives up after 3 more tries', () => {
    const error = vi.fn();
    http.get('/users').subscribe({ error });
    for (const wait of [500, 1000, 2000]) {
      backend.expectOne('/users').flush(PAUSED, UNAVAILABLE);
      vi.advanceTimersByTime(wait);
    }
    backend.expectOne('/users').flush(PAUSED, UNAVAILABLE);
    vi.advanceTimersByTime(60_000);
    expect(error).toHaveBeenCalledTimes(1);
  });

  it('never repeats a write, a real failure, or a call that opted out', () => {
    const error = vi.fn();
    http.post('/users', {}).subscribe({ error });
    backend.expectOne('/users').flush(PAUSED, UNAVAILABLE);
    http.get('/down').subscribe({ error });
    backend.expectOne('/down').flush(DOWN, UNAVAILABLE);
    http.get('/trips', { context: new HttpContext().set(RETRY_WHEN_PAUSED, false) }).subscribe({ error });
    backend.expectOne('/trips').flush(PAUSED, UNAVAILABLE);
    vi.advanceTimersByTime(60_000);
    expect(error).toHaveBeenCalledTimes(3);
  });

  it('no toast for an outage the page shows itself, but still one for any other error', () => {
    http.get('/users', { context: pageShowsOutage() }).subscribe({ error: () => undefined });
    backend.expectOne('/users').flush(DOWN, UNAVAILABLE);
    expect(toast.error).not.toHaveBeenCalled();
    http.get('/users', { context: pageShowsOutage() }).subscribe({ error: () => undefined });
    backend.expectOne('/users').flush({ message: 'Boom' }, { status: 500, statusText: 'Error' });
    expect(toast.error).toHaveBeenCalledWith('Boom');
  });
});
