import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { messageOf, SKIP_ERROR_TOAST } from '@core/http/error.interceptor';
import { ToastService } from '@shared/ui/toast.service';
import { ExperienceSession } from '../data-access/session';
import { EXPERIENCE_SILENT } from './experience-silent';

export { EXPERIENCE_SILENT };

const OWN_SERVICES = /\/(experience-service|notification-service)\/api\//;
const NOTIFICATION_SERVICE = /\/notification-service\/api\//;

/** User message for an error of experience-service / notification-service. */
export function experienceErrorMessage(err: HttpErrorResponse): string {
  switch (err.status) {
    case 0:
      return 'Cannot reach the api-gateway (is it running on 8888?).';
    case 401:
      return 'Your session has expired. Please log in again.';
    case 403:
      return 'You are not allowed to do this: only the owner of the experience or an administrator can.';
    case 404:
      // the gateway also answers 404 when Eureka lists no available notification-service
      if (NOTIFICATION_SERVICE.test(err.url ?? '')) {
        return 'Notifications are unavailable for now. Please try again later.';
      }
      return 'This experience does not exist or is not published.';
    case 503:
      return `Service temporarily unavailable: ${messageOf(err)}`;
    default:
      return messageOf(err);
  }
}

/**
 * Registered on the experience routes only (provideHttpClient(withRequestsMadeViaParent(), ...)):
 * handles 401/403 of the experience and notification APIs with a clear message, and tells the
 * global interceptor to stay silent so the user does not get two messages (or a jump to /forbidden
 * for a simple "not the owner" refusal).
 */
export const experienceErrorsInterceptor: HttpInterceptorFn = (req, next) => {
  if (!OWN_SERVICES.test(req.url)) {
    return next(req);
  }
  const toast = inject(ToastService);
  const session = inject(ExperienceSession);
  const silent = req.headers.has(EXPERIENCE_SILENT);
  const request = req.clone({ headers: req.headers.delete(EXPERIENCE_SILENT).set(SKIP_ERROR_TOAST, '1') });

  return next(request).pipe(
    catchError((err: HttpErrorResponse) => {
      if (!silent) {
        toast.error(experienceErrorMessage(err));
        if (err.status === 401) {
          session.login();
        }
      }
      return throwError(() => err);
    }),
  );
};
