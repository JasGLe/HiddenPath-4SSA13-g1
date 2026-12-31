import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';
import { pageShowsOutage } from '@core/http/outage';
import { GuideApplication, GuideApplicationCreateRequest, GuideApplicationStatus, PageQuery } from './models';

@Injectable({ providedIn: 'root' })
export class GuideApplicationsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('user-reputation-service')}/guide-applications`;

  apply(body: GuideApplicationCreateRequest): Observable<GuideApplication> {
    return this.http.post<GuideApplication>(this.base, body);
  }

  /** Latest application of the current user, or null (204). */
  mine(): Observable<GuideApplication | null> {
    return this.http.get<GuideApplication>(`${this.base}/me`, { observe: 'response', context: pageShowsOutage() }).pipe(map((r) => r.body ?? null));
  }

  /** Admin only. */
  list(filter: { status?: GuideApplicationStatus | null } & PageQuery): Observable<Page<GuideApplication>> {
    return this.http.get<Page<GuideApplication>>(this.base, { params: cleanParams(filter), context: pageShowsOutage() });
  }

  /** Admin only. APPROVED also gives the Keycloak "guide" role. */
  decide(id: string, status: 'APPROVED' | 'REJECTED', adminNote: string | null): Observable<GuideApplication> {
    return this.http.patch<GuideApplication>(`${this.base}/${id}`, { status, adminNote });
  }
}
