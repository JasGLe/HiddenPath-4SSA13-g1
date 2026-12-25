import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';
import {
  BookingReadiness, Experience, ExperienceFilter, ExperienceRequest, ExperienceStatus, GuideReputationView, PageQuery,
  SubmissionResult,
} from './models';

/** experience-service through the api-gateway (/experience-service/api/experiences). */
@Injectable({ providedIn: 'root' })
export class ExperiencesApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('experience-service')}/experiences`;

  search(filter: ExperienceFilter & PageQuery): Observable<Page<Experience>> {
    return this.http.get<Page<Experience>>(this.base, { params: cleanParams(filter) });
  }

  /** Experiences of the connected guide, every status (GET /mine). */
  mine(query: PageQuery & { status?: ExperienceStatus | null } = {}): Observable<Page<Experience>> {
    return this.http.get<Page<Experience>>(`${this.base}/mine`, { params: cleanParams(query) });
  }

  get(id: string): Observable<Experience> {
    return this.http.get<Experience>(`${this.base}/${id}`);
  }

  create(body: ExperienceRequest): Observable<Experience> {
    return this.http.post<Experience>(this.base, body);
  }

  update(id: string, body: ExperienceRequest): Observable<Experience> {
    return this.http.put<Experience>(`${this.base}/${id}`, body);
  }

  submit(id: string): Observable<SubmissionResult> {
    return this.http.post<SubmissionResult>(`${this.base}/${id}/submit`, {});
  }

  publish(id: string): Observable<Experience> {
    return this.http.put<Experience>(`${this.base}/${id}/publish`, {});
  }

  reject(id: string, reason: string): Observable<Experience> {
    return this.http.put<Experience>(`${this.base}/${id}/reject`, { reason });
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  guideReputation(id: string): Observable<GuideReputationView> {
    return this.http.get<GuideReputationView>(`${this.base}/${id}/guide-reputation`);
  }

  bookingReadiness(id: string, guideProfileId: number, start: string, end: string): Observable<BookingReadiness> {
    return this.http.get<BookingReadiness>(`${this.base}/${id}/booking-readiness`, {
      params: { guideProfileId, start, end },
    });
  }
}
