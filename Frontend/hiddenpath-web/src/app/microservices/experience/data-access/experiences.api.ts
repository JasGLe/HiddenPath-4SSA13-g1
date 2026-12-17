import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';
import { Experience, ExperienceFilter, ExperienceRequest, ExperienceStatus, PageQuery } from './models';

@Injectable({ providedIn: 'root' })
export class ExperiencesApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('experience-service')}/experiences`;

  search(filter: ExperienceFilter & PageQuery): Observable<Page<Experience>> {
    return this.http.get<Page<Experience>>(this.base, { params: cleanParams(filter) });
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

  submit(id: string): Observable<{ experienceId: string; status: ExperienceStatus; message: string }> {
    return this.http.post<{ experienceId: string; status: ExperienceStatus; message: string }>(`${this.base}/${id}/submit`, {});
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
}