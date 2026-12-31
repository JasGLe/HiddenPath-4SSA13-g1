import { HttpClient, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { SKIP_ERROR_TOAST } from '@core/http/error.interceptor';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';

export interface HomeExperience {
  id: string;
  title: string;
  city: string;
  price: number;
  durationMinutes: number;
  categoryName: string | null;
  coverImageUrl: string | null;
}
export interface HomeUser { id: string; trustLevel: string; }

/** The few numbers the two home pages show, from several services. Every error is left to the page. */
@Injectable({ providedIn: 'root' })
export class HomeApi {
  private readonly http = inject(HttpClient);
  private readonly users = serviceUrl('user-reputation-service');
  private readonly experiences = serviceUrl('experience-service');
  private readonly notifications = serviceUrl('notification-service');

  private get<T>(url: string, params: object = {}): Observable<T> {
    return this.http.get<T>(url, {
      params: cleanParams(params), headers: new HttpHeaders({ [SKIP_ERROR_TOAST]: '1' }),
    });
  }

  private count(url: string, params: object = {}): Observable<number> {
    return this.get<{ totalElements?: number; page?: { totalElements: number } }>(url, { ...params, size: 1 })
      .pipe(map((p) => p.totalElements ?? p.page?.totalElements ?? 0));
  }

  // --- back office ---
  userCount() { return this.count(`${this.users}/users`); }
  pendingReports() { return this.count(`${this.users}/reports`, { status: 'PENDING' }); }
  pendingApplications() { return this.count(`${this.users}/guide-applications`, { status: 'PENDING' }); }
  pendingAppeals() { return this.count(`${this.users}/suspension-appeals`, { status: 'PENDING' }); }
  experienceCount(status: string) { return this.count(`${this.experiences}/experiences`, { status }); }

  // --- front office ---
  published(size: number) {
    return this.get<Page<HomeExperience>>(`${this.experiences}/experiences`, { status: 'PUBLISHED', size }).pipe(map((p) => p.content));
  }
  myExperienceCount(status: string) { return this.count(`${this.experiences}/experiences/mine`, { status }); }
  me() { return this.get<HomeUser>(`${this.users}/users/me`); }
  reputation(id: string) { return this.get<{ averageRating: number; totalReviews: number }>(`${this.users}/users/${id}/reputation`); }
  /** null: never applied. */
  application() { return this.get<{ status: string } | null>(`${this.users}/guide-applications/me`); }
  unread() { return this.get<{ count: number }>(`${this.notifications}/notifications/unread-count`).pipe(map((r) => r.count)); }
}
