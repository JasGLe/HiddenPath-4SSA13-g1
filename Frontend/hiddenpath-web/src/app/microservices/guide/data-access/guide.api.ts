import { HttpClient, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { SKIP_ERROR_TOAST } from '@core/http/error.interceptor';
import { serviceUrl } from '@core/http/gateway';
import {
  AvailabilityCheckResponse,
  AvailabilitySlot,
  AvailabilitySlotRequest,
  Guide,
  UnavailabilityPeriod,
  UnavailabilityPeriodRequest,
} from './models';

@Injectable()
export class GuideApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('guide-service')}/v1/guides`;

  /** The logged-in guide and their calendar number. The page shows the errors. */
  me(): Observable<Guide> {
    return this.http.get<Guide>(`${this.base}/me`, { headers: new HttpHeaders({ [SKIP_ERROR_TOAST]: '1' }) });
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
