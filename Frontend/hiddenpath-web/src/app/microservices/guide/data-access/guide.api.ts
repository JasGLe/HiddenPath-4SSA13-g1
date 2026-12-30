import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { serviceUrl } from '@core/http/gateway';
import {
  AvailabilityCheckResponse,
  AvailabilitySlot,
  AvailabilitySlotRequest,
  Guide,
  GuideRequest,
  UnavailabilityPeriod,
  UnavailabilityPeriodRequest,
} from './models';

@Injectable()
export class GuideApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('guide-service')}/api/v1/guides`;

  getAll(): Observable<Guide[]> {
    return this.http.get<Guide[]>(this.base);
  }

  get(id: number): Observable<Guide> {
    return this.http.get<Guide>(`${this.base}/${id}`);
  }

  create(body: GuideRequest): Observable<Guide> {
    return this.http.post<Guide>(this.base, body);
  }

  update(id: number, body: GuideRequest): Observable<Guide> {
    return this.http.put<Guide>(`${this.base}/${id}`, body);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  addAvailabilitySlot(guideId: number, body: AvailabilitySlotRequest): Observable<AvailabilitySlot> {
    return this.http.post<AvailabilitySlot>(
      `${this.base}/${guideId}/availability/slots`, body
    );
  }

  checkAvailability(
    guideId: number,
    requestedStart: string,
    requestedEnd: string
  ): Observable<AvailabilityCheckResponse> {
    return this.http.get<AvailabilityCheckResponse>(
      `${this.base}/${guideId}/availability/check`,
      { params: { requestedStart, requestedEnd } }
    );
  }

  declareUnavailability(
    guideId: number,
    body: UnavailabilityPeriodRequest
  ): Observable<UnavailabilityPeriod> {
    return this.http.post<UnavailabilityPeriod>(
      `${this.base}/${guideId}/unavailability`, body
    );
  }

  getUnavailability(guideId: number): Observable<UnavailabilityPeriod[]> {
    return this.http.get<UnavailabilityPeriod[]>(
      `${this.base}/${guideId}/unavailability`
    );
  }
}
