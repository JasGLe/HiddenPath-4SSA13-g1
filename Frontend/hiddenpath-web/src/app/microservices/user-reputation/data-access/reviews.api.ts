import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { cleanParams, Page, serviceUrl } from '@core/http/gateway';
import { PageQuery, Review, ReviewCreateRequest } from './models';

@Injectable({ providedIn: 'root' })
export class ReviewsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('user-reputation-service')}/reviews`;

  create(body: ReviewCreateRequest): Observable<Review> {
    return this.http.post<Review>(this.base, body);
  }

  search(filter: { experienceId?: string | null; guideId?: string | null; authorId?: string | null } & PageQuery):
      Observable<Page<Review>> {
    return this.http.get<Page<Review>>(this.base, { params: cleanParams(filter) });
  }

  /** Author or admin. */
  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }
}
