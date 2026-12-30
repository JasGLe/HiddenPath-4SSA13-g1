import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { cleanParams, serviceUrl } from '@core/http/gateway';
import { NotificationLanguage, NotificationPreferences } from './insights.models';
import { AppNotification, NotificationPage } from './models';

/** notification-service through the api-gateway only (/notification-service/api/notifications). */
@Injectable({ providedIn: 'root' })
export class NotificationsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('notification-service')}/notifications`;

  /** lang = language of the titles and messages (fr or en); omitted = saved preference, then the browser language. */
  mine(query: {
    page?: number; size?: number; isRead?: boolean | null; type?: string | null; lang?: NotificationLanguage | null;
  } = {}): Observable<NotificationPage> {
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

  preferences(): Observable<NotificationPreferences> {
    return this.http.get<NotificationPreferences>(`${this.base}/preferences`);
  }

  /** Replaces the preferences. A type that requires an action (rejection...) is refused with 400. */
  savePreferences(language: NotificationLanguage | null, mutedTypes: string[]): Observable<NotificationPreferences> {
    return this.http.put<NotificationPreferences>(`${this.base}/preferences`, { language, mutedTypes });
  }
}
