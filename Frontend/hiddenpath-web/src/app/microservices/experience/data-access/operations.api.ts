import { HttpClient, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { serviceUrl } from '@core/http/gateway';
import { EXPERIENCE_SILENT } from '../security/experience-errors.interceptor';
import {
  ChaosFault, ChaosRequest, NotificationStats, OutboxStats, ResilienceState, Trace,
} from './insights.models';

/** Administrator endpoints: outbox, trace, circuit breakers, simulated failures, notification statistics. */
@Injectable({ providedIn: 'root' })
export class OperationsApi {
  private readonly http = inject(HttpClient);
  private readonly experiences = `${serviceUrl('experience-service')}/experiences`;
  private readonly notifications = `${serviceUrl('notification-service')}/notifications`;
  private readonly silent = { headers: new HttpHeaders({ [EXPERIENCE_SILENT]: '1' }) };

  outboxStats(): Observable<OutboxStats> {
    return this.http.get<OutboxStats>(`${this.experiences}/outbox/stats`);
  }

  /** Puts the events that failed 10 times back in the queue of the relay. */
  retryFailed(): Observable<{ requeued: number }> {
    return this.http.post<{ requeued: number }>(`${this.experiences}/outbox/retry-failed`, {});
  }

  /** 400 when the id is not a UUID: the page shows the message next to the field. */
  trace(correlationId: string): Observable<Trace> {
    return this.http.get<Trace>(`${this.experiences}/trace/${encodeURIComponent(correlationId)}`, this.silent);
  }

  resilienceState(): Observable<ResilienceState> {
    return this.http.get<ResilienceState>(`${this.experiences}/resilience/state`);
  }

  /** 409 when the service was not started with CHAOS_ENABLED=true. */
  injectFault(request: ChaosRequest): Observable<ChaosFault> {
    return this.http.post<ChaosFault>(`${this.experiences}/chaos`, request);
  }

  clearFaults(): Observable<void> {
    return this.http.delete<void>(`${this.experiences}/chaos`);
  }

  notificationStats(): Observable<NotificationStats> {
    return this.http.get<NotificationStats>(`${this.notifications}/admin/stats`);
  }
}
