import { inject, Injectable } from '@angular/core';
import Keycloak from 'keycloak-js';
import { Observable, Subscriber } from 'rxjs';
import { serviceUrl } from '@core/http/gateway';
import { NotificationLanguage } from './insights.models';
import { AppNotification } from './models';

/** What the live stream of notification-service sends. */
export type StreamEvent =
  | { kind: 'connected'; unread: number; instance: string | null }
  | { kind: 'notification'; notification: AppNotification };

/**
 * Incremental parser of a Server-Sent Events body: network chunks do not follow the event
 * boundaries, so the text is buffered until a blank line ends an event. Comment lines
 * (": heartbeat") and unknown events are ignored.
 */
export class SseParser {
  private buffer = '';

  push(chunk: string): StreamEvent[] {
    this.buffer += chunk.replace(/\r\n/g, '\n');
    const events: StreamEvent[] = [];
    let end = this.buffer.indexOf('\n\n');
    while (end >= 0) {
      const event = SseParser.parse(this.buffer.slice(0, end));
      if (event) { events.push(event); }
      this.buffer = this.buffer.slice(end + 2);
      end = this.buffer.indexOf('\n\n');
    }
    return events;
  }

  private static parse(block: string): StreamEvent | null {
    let name = '';
    const data: string[] = [];
    for (const line of block.split('\n')) {
      if (line.startsWith('event:')) { name = line.slice(6).trim(); }
      if (line.startsWith('data:')) { data.push(line.slice(5).trim()); }
    }
    if (data.length === 0) { return null; }
    try {
      const payload = JSON.parse(data.join('\n'));
      if (name === 'connected') {
        return { kind: 'connected', unread: Number(payload.unread ?? 0), instance: payload.instance ?? null };
      }
      return name === 'notification' ? { kind: 'notification', notification: payload as AppNotification } : null;
    } catch {
      return null;
    }
  }
}

/**
 * Live notifications: GET /notification-service/api/notifications/stream (Server-Sent Events).
 * The browser EventSource cannot send an Authorization header, so the stream is read with fetch
 * and the Keycloak bearer token. Unsubscribing closes the connection.
 */
@Injectable({ providedIn: 'root' })
export class NotificationStream {
  private readonly keycloak = inject(Keycloak);
  private readonly url = `${serviceUrl('notification-service')}/notifications/stream`;

  connect(lang: NotificationLanguage | null = null): Observable<StreamEvent> {
    return new Observable<StreamEvent>((subscriber) => {
      const abort = new AbortController();
      this.read(lang, abort.signal, subscriber).catch((error: unknown) => {
        if (!abort.signal.aborted) { subscriber.error(error); }
      });
      return () => abort.abort();
    });
  }

  private async read(lang: NotificationLanguage | null, signal: AbortSignal, subscriber: Subscriber<StreamEvent>): Promise<void> {
    // a stream lives longer than a token: refresh it before every (re)connection
    await this.keycloak.updateToken(30);
    const response = await fetch(lang ? `${this.url}?lang=${lang}` : this.url, {
      headers: { Authorization: `Bearer ${this.keycloak.token}`, Accept: 'text/event-stream' },
      signal,
    });
    if (!response.ok || !response.body) {
      throw new Error(`Live notifications unavailable (HTTP ${response.status})`);
    }
    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    const parser = new SseParser();
    for (;;) {
      const { done, value } = await reader.read();
      if (done) { break; }
      for (const event of parser.push(decoder.decode(value, { stream: true }))) {
        subscriber.next(event);
      }
    }
    subscriber.complete();
  }
}
