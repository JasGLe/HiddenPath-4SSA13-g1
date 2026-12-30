import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';
import { pageShowsOutage } from '@core/http/outage';
import { PageQuery, Report, ReportCreateRequest, ReportStatus, ReportTargetType, ReportUpdateRequest } from './models';

@Injectable({ providedIn: 'root' })
export class ReportsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('user-reputation-service')}/reports`;

  create(body: ReportCreateRequest): Observable<Report> {
    return this.http.post<Report>(this.base, body);
  }

  /** Admin only. */
  list(filter: { status?: ReportStatus | null; targetType?: ReportTargetType | null; targetId?: string | null } & PageQuery):
      Observable<Page<Report>> {
    return this.http.get<Page<Report>>(this.base, { params: cleanParams(filter), context: pageShowsOutage() });
  }

  /** Admin only. RESOLVED on a USER report can auto-suspend the user (3 different reporters in 90 days). */
  update(id: string, body: ReportUpdateRequest): Observable<Report> {
    return this.http.patch<Report>(`${this.base}/${id}`, body);
  }
}
