import { HttpClient, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';
import { pageShowsOutage, RETRY_WHEN_PAUSED } from '@core/http/outage';
import { SKIP_ERROR_TOAST } from '@core/http/error.interceptor';
import {
  GuideBadges, PageQuery, Reputation, ReputationPoint, ReviewableExperience, TravelerProfile, User, UserCreateRequest, UserStatus, UserUpdateRequest,
} from './models';

/** /api/users/** of user-reputation-service, through the api-gateway. */
@Injectable({ providedIn: 'root' })
export class UsersApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('user-reputation-service')}/users`;

  /** 404 means "no profile yet": the caller handles it, so no error toast. */
  me(): Observable<User> {
    return this.http.get<User>(`${this.base}/me`, { headers: new HttpHeaders({ [SKIP_ERROR_TOAST]: '1' }) });
  }

  createMe(body: UserCreateRequest): Observable<User> {
    return this.http.post<User>(this.base, body);
  }

  updateMe(body: UserUpdateRequest): Observable<User> {
    return this.http.patch<User>(`${this.base}/me`, body);
  }

  getById(id: string): Observable<User> {
    return this.http.get<User>(`${this.base}/${id}`, { context: pageShowsOutage() });
  }

  /** Admin only. */
  list(filter: { status?: UserStatus | null; q?: string | null } & PageQuery): Observable<Page<User>> {
    return this.http.get<Page<User>>(this.base, { params: cleanParams(filter), context: pageShowsOutage() });
  }

  /** Admin only. */
  setStatus(id: string, status: UserStatus): Observable<User> {
    return this.http.patch<User>(`${this.base}/${id}`, { status });
  }

  reputation(guideId: string): Observable<Reputation> {
    return this.http.get<Reputation>(`${this.base}/${guideId}/reputation`, { context: pageShowsOutage() });
  }

  /** An extra on the pages that show it: no error toast. */
  guideBadges(guideId: string): Observable<GuideBadges> {
    return this.http.get<GuideBadges>(`${this.base}/${guideId}/badges`,
      { headers: new HttpHeaders({ [SKIP_ERROR_TOAST]: '1' }) });
  }

  /** Oldest first; for the guide and admins. An extra on the pages that show it: no error toast. */
  reputationHistory(guideId: string): Observable<ReputationPoint[]> {
    return this.http.get<ReputationPoint[]>(`${this.base}/${guideId}/reputation/history`,
      { headers: new HttpHeaders({ [SKIP_ERROR_TOAST]: '1' }) });
  }

  /** Calls booking-service + experience-service; errors are left to the caller (no toast). */
  travelerProfile(userId: string): Observable<TravelerProfile> {
    return this.http.get<TravelerProfile>(`${this.base}/${userId}/traveler-profile`,
      { headers: new HttpHeaders({ [SKIP_ERROR_TOAST]: '1' }), context: pageShowsOutage().set(RETRY_WHEN_PAUSED, false) });
  }

  /** Calls booking-service + experience-service too. */
  reviewableExperiences(): Observable<ReviewableExperience[]> {
    return this.http.get<ReviewableExperience[]>(`${this.base}/me/reviewable-experiences`,
      { context: pageShowsOutage().set(RETRY_WHEN_PAUSED, false) });
  }
}
