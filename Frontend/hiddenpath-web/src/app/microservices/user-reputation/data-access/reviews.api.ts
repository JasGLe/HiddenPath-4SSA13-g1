import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';
import { pageShowsOutage } from '@core/http/outage';
import { PageQuery, Review, ReviewCreateRequest } from './models';

@Injectable({ providedIn: 'root' })
export class ReviewsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('user-reputation-service')}/reviews`;

  create(body: ReviewCreateRequest): Observable<Review> {
    return this.http.post<Review>(this.base, body);
  }

  /** includeHidden only works for an admin, or for the author on their own list. */
  search(filter: { experienceId?: string | null; guideId?: string | null; authorId?: string | null; includeHidden?: boolean } & PageQuery):
      Observable<Page<Review>> {
    return this.http.get<Page<Review>>(this.base, { params: cleanParams(filter), context: pageShowsOutage() });
  }

  /** Reviewed guide only: writes or replaces the public reply. */
  reply(id: string, text: string): Observable<Review> {
    return this.http.put<Review>(`${this.base}/${id}/reply`, { text });
  }

  /** The guide or an admin. */
  deleteReply(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}/reply`);
  }

  /** Author or admin. */
  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }
}
