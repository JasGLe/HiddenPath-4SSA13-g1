import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { cleanParams, serviceUrl } from '@core/http/gateway';
import { AppNotification, NotificationPage } from './models';

/** notification-service through the api-gateway only (/notification-service/api/notifications). */
@Injectable({ providedIn: 'root' })
export class NotificationsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('notification-service')}/notifications`;

  mine(query: { page?: number; size?: number; isRead?: boolean | null; type?: string | null } = {}): Observable<NotificationPage> {
    return this.http.get<NotificationPage>(`${this.base}/mine`, { params: cleanParams(query) });
  }

  unreadCount(): Observable<{ count: number }> {
    return this.http.get<{ count: number }>(`${this.base}/unread-count`);
  }

  markRead(id: string): Observable<AppNotification> {
    return this.http.patch<AppNotification>(`${this.base}/${id}/read`, {});
  }

  readAll(): Observable<{ updated: number }> {
    return this.http.post<{ updated: number }>(`${this.base}/read-all`, {});
  }
}
