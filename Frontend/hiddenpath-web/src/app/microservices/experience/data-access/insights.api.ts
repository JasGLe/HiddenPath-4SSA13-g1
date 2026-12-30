import { HttpClient, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { serviceUrl } from '@core/http/gateway';
import { EXPERIENCE_SILENT } from '../security/experience-errors.interceptor';
import {
  ExperienceOverview, PriceSuggestion, QualityScore, TimelineEntry, ValidationReport,
} from './insights.models';

/** Moderation report, quality score, price suggestion, status history and overview of one experience. */
@Injectable({ providedIn: 'root' })
export class ExperienceInsightsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('experience-service')}/experiences`;
  /** The page shows these errors itself (e.g. "no report yet"). */
  private readonly silent = { headers: new HttpHeaders({ [EXPERIENCE_SILENT]: '1' }) };

  /** Runs every moderation rule without submitting: nothing is changed on the server. */
  validatePreview(id: string): Observable<ValidationReport> {
    return this.http.post<ValidationReport>(`${this.base}/${id}/validate-preview`, {});
  }

  /** Report of the last automatic moderation; 404 when the experience was never submitted. */
  validationReport(id: string): Observable<ValidationReport> {
    return this.http.get<ValidationReport>(`${this.base}/${id}/validation-report`, this.silent);
  }

  qualityScore(id: string): Observable<QualityScore> {
    return this.http.get<QualityScore>(`${this.base}/${id}/quality-score`, this.silent);
  }

  priceSuggestion(id: string): Observable<PriceSuggestion> {
    return this.http.get<PriceSuggestion>(`${this.base}/${id}/price-suggestion`, this.silent);
  }

  timeline(id: string): Observable<TimelineEntry[]> {
    return this.http.get<TimelineEntry[]>(`${this.base}/${id}/timeline`, this.silent);
  }

  overview(id: string): Observable<ExperienceOverview> {
    return this.http.get<ExperienceOverview>(`${this.base}/${id}/overview`, this.silent);
  }
}
