import { HttpContext, HttpContextToken, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { retry, throwError, timer } from 'rxjs';

/** The page shows <app-unavailable> when a service is down, so the global toast stays quiet for outages (only). */
export const PAGE_SHOWS_OUTAGE = new HttpContextToken<boolean>(() => false);

/** False for calls that fail because of a service behind the called one: waiting would not help. */
export const RETRY_WHEN_PAUSED = new HttpContextToken<boolean>(() => true);

/** Request options of a GET whose page shows <app-unavailable> itself. */
export function pageShowsOutage(): HttpContext {
  return new HttpContext().set(PAGE_SHOWS_OUTAGE, true);
}

/** Gateway not reached, or a service behind it that cannot be reached. */
export function isOutage(err: unknown): boolean {
  return err instanceof HttpErrorResponse && [0, 502, 503, 504].includes(err.status);
}

/** Texts of FallbackController (api-gateway): why the gateway answered instead of the service. */
function reasonOf(err: unknown): string {
  const reason = err instanceof HttpErrorResponse ? err.error?.reason : null;
  return typeof reason === 'string' ? reason : '';
}

/** Circuit breaker open or testing the service: the call was refused at once and never left the gateway. */
export function isPaused(err: unknown): boolean {
  return isOutage(err) && reasonOf(err).startsWith('Circuit ouvert');
}

/** The called service itself is gone, not one it depends on. */
export function isServiceGone(err: unknown): boolean {
  return ['Aucune instance', 'Instance injoignable'].some((r) => reasonOf(err).startsWith(r));
}

const DELAYS = [500, 1000, 2000];

/**
 * After an outage the circuit breaker lets only 3 calls through and refuses the others, so a page that
 * sends more calls than that stayed half empty until a reload. Refused GETs are sent again here.
 */
export const pausedRetryInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.method !== 'GET' || !req.context.get(RETRY_WHEN_PAUSED)) {
    return next(req);
  }
  return next(req).pipe(retry({
    count: DELAYS.length,
    delay: (err, attempt) => (isPaused(err) ? timer(DELAYS[attempt - 1]) : throwError(() => err)),
  }));
};
