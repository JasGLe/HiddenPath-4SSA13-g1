import { TestBed } from '@angular/core/testing';
import Keycloak from 'keycloak-js';
import { firstValueFrom, take, toArray } from 'rxjs';
import { NotificationStream, SseParser } from './notification-stream';

const URL = 'http://localhost:8888/notification-service/api/notifications/stream';
const CONNECTED = 'event: connected\ndata: {"unread":3,"instance":"replica-1"}\n\n';
const NOTIFICATION = 'event: notification\ndata: {"id":"n1","type":"EXPERIENCE_REJECTED","title":"Rejected","message":"m","isRead":false}\n\n';

describe('SseParser', () => {
  it('reads an event split across several network chunks', () => {
    const parser = new SseParser();
    expect(parser.push('event: conn')).toEqual([]);
    expect(parser.push('ected\ndata: {"unread":3,')).toEqual([]);
    expect(parser.push('"instance":"replica-1"}\n\n')).toEqual([{ kind: 'connected', unread: 3, instance: 'replica-1' }]);
  });

  it('reads several events of one chunk, with CRLF line ends', () => {
    const events = new SseParser().push((CONNECTED + NOTIFICATION).replace(/\n/g, '\r\n'));
    expect(events.map((e) => e.kind)).toEqual(['connected', 'notification']);
    expect(events[1]).toMatchObject({ notification: { id: 'n1', type: 'EXPERIENCE_REJECTED' } });
  });

  it('ignores heartbeats, unknown events and malformed payloads', () => {
    const parser = new SseParser();
    expect(parser.push(': heartbeat\n\n')).toEqual([]);
    expect(parser.push('event: other\ndata: {"a":1}\n\n')).toEqual([]);
    expect(parser.push('event: notification\ndata: {not json\n\n')).toEqual([]);
    expect(parser.push(NOTIFICATION).length).toBe(1);
  });
});

describe('NotificationStream', () => {
  const keycloak = { token: 'jwt-1', updateToken: vi.fn() };
  const fetchMock = vi.fn();

  function body(...chunks: string[]): ReadableStream<Uint8Array> {
    const encoder = new TextEncoder();
    return new ReadableStream<Uint8Array>({
      start(controller) {
        chunks.forEach((chunk) => controller.enqueue(encoder.encode(chunk)));
        controller.close();
      },
    });
  }

  beforeEach(() => {
    keycloak.updateToken.mockReset().mockResolvedValue(true);
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    TestBed.configureTestingModule({ providers: [{ provide: Keycloak, useValue: keycloak }] });
  });

  afterEach(() => vi.unstubAllGlobals());

  it('refreshes the token, sends it as a bearer and emits the events of the stream', async () => {
    fetchMock.mockResolvedValue({ ok: true, status: 200, body: body(CONNECTED, NOTIFICATION) });

    const events = await firstValueFrom(TestBed.inject(NotificationStream).connect('en').pipe(toArray()));

    expect(keycloak.updateToken).toHaveBeenCalledWith(30);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe(`${URL}?lang=en`);
    expect(init.headers.Authorization).toBe('Bearer jwt-1');
    expect(events.map((e) => e.kind)).toEqual(['connected', 'notification']);
  });

  it('fails when the gateway refuses the stream, so that the page can reconnect', async () => {
    fetchMock.mockResolvedValue({ ok: false, status: 503, body: null });

    await expect(firstValueFrom(TestBed.inject(NotificationStream).connect())).rejects.toThrow('HTTP 503');
    expect(fetchMock.mock.calls[0][0]).toBe(URL);
  });

  it('closes the connection when the subscriber leaves', async () => {
    let signal: AbortSignal | undefined;
    fetchMock.mockImplementation((_: string, init: { signal: AbortSignal }) => {
      signal = init.signal;
      const encoder = new TextEncoder();
      // a stream that stays open, like the real one
      return Promise.resolve({ ok: true, status: 200, body: new ReadableStream<Uint8Array>({ start: (c) => c.enqueue(encoder.encode(CONNECTED)) }) });
    });

    await firstValueFrom(TestBed.inject(NotificationStream).connect().pipe(take(1)));

    expect(signal?.aborted).toBe(true);
  });
});
