import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { EXPERIENCE_SILENT } from '../security/experience-silent';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';
import {
  BookingReadiness, Experience, ExperienceFilter, ExperienceRequest, ExperienceStatus, GuideProfileOption, GuideReputationView,
  PageQuery,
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

  /** Only the dates: the backend knows the calendar connected by the guide. The page shows the error itself. */
  bookingReadiness(id: string, start: string, end: string): Observable<BookingReadiness> {
    return this.http.get<BookingReadiness>(`${this.base}/${id}/booking-readiness`, {
      params: { start, end }, headers: { [EXPERIENCE_SILENT]: '1' },
    });
  }

  guideProfiles(): Observable<GuideProfileOption[]> {
    return this.http.get<GuideProfileOption[]>(`${this.base}/guide-profiles`, { headers: { [EXPERIENCE_SILENT]: '1' } });
  }

  /** null disconnects the calendar. */
  linkGuideProfile(id: string, guideProfileId: number | null): Observable<Experience> {
    return this.http.put<Experience>(`${this.base}/${id}/guide-profile`, { guideProfileId });
  }
}
