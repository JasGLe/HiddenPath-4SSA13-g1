import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';
import { pageShowsOutage } from '@core/http/outage';
import { Appeal, AppealStatus, PageQuery } from './models';

@Injectable({ providedIn: 'root' })
export class AppealsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('user-reputation-service')}/suspension-appeals`;

  /** Suspended users only, one open appeal at a time. */
  submit(message: string): Observable<Appeal> {
    return this.http.post<Appeal>(this.base, { message });
  }

  /** Latest appeal of the current user, or null (204). */
  mine(): Observable<Appeal | null> {
    return this.http.get<Appeal>(`${this.base}/me`, { observe: 'response', context: pageShowsOutage() }).pipe(map((r) => r.body ?? null));
  }

  /** Admin only. */
  list(filter: { status?: AppealStatus | null } & PageQuery): Observable<Page<Appeal>> {
    return this.http.get<Page<Appeal>>(this.base, { params: cleanParams(filter), context: pageShowsOutage() });
  }

  /** Admin only. ACCEPTED also reactivates the account. */
  decide(id: string, status: 'ACCEPTED' | 'REJECTED', adminNote: string | null): Observable<Appeal> {
    return this.http.patch<Appeal>(`${this.base}/${id}`, { status, adminNote });
  }
}
