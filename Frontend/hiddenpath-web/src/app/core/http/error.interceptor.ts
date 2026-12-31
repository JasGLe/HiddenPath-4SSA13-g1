import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { ToastService } from '@shared/ui/toast.service';
import { isOutage, PAGE_SHOWS_OUTAGE } from './outage';

/** Header a caller can set to handle an error itself (e.g. 404 on GET /me = no profile yet). */
export const SKIP_ERROR_TOAST = 'X-Skip-Error-Toast';

export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const toast = inject(ToastService);
  const router = inject(Router);
  const silent = req.headers.has(SKIP_ERROR_TOAST);
  const request = silent ? req.clone({ headers: req.headers.delete(SKIP_ERROR_TOAST) }) : req;

  return next(request).pipe(
    catchError((err: HttpErrorResponse) => {
      if (!silent && !(req.context.get(PAGE_SHOWS_OUTAGE) && isOutage(err))) {
        if (err.status === 403) {
          router.navigateByUrl('/forbidden');
        } else if (err.status === 0) {
          toast.error('Cannot reach the api-gateway (is it running on 8888?)');
        } else {
          toast.error(messageOf(err));
        }
      }
      return throwError(() => err);
    }),
  );
};

/** Best message from a Spring / ASP.NET error body. */
export function messageOf(err: HttpErrorResponse): string {
  const body = err.error;
  if (body && typeof body === 'object') {
    return body.message ?? body.detail ?? body.title ?? body.error ?? `Error ${err.status}`;
  }
  if (typeof body === 'string' && body.length > 0 && body.length < 300) {
    return body;
  }
  return `Error ${err.status}`;
}
