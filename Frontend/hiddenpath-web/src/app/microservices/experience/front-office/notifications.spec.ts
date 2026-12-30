import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { Subject } from 'rxjs';
import { ToastService } from '@shared/ui/toast.service';
import { NotificationPreferences } from '../data-access/insights.models';
import { AppNotification } from '../data-access/models';
import { NotificationStream, StreamEvent } from '../data-access/notification-stream';
import { NotificationsPage, RECONNECT_DELAY_MS } from './notifications.page';

const NOTIF = 'http://localhost:8888/notification-service/api/notifications';

function notification(id: string, extra: Partial<AppNotification> = {}): AppNotification {
  return { id, userId: 'u', type: 'EXPERIENCE_PUBLISHED', title: 'Title ' + id, message: 'm', isRead: false, createdAt: '2026-12-30T10:00:00Z', ...extra };
}

function preferences(extra: Partial<NotificationPreferences> = {}): NotificationPreferences {
  return {
    language: null, mutedTypes: [], mutableTypes: ['EXPERIENCE_SUBMITTED', 'EXPERIENCE_PUBLISHED'],
    alwaysDeliveredTypes: ['EXPERIENCE_REJECTED'], updatedAt: null, ...extra,
  };
}

describe('NotificationsPage', () => {
  let http: HttpTestingController;
  /** One subject per connection opened by the page. */
  let connections: Subject<StreamEvent>[];
  const toast = { success: vi.fn(), error: vi.fn() };
  const stream = { connect: vi.fn() };

  beforeEach(() => {
    connections = [];
    toast.success.mockReset();
    stream.connect.mockReset().mockImplementation(() => {
      const subject = new Subject<StreamEvent>();
      connections.push(subject);
      return subject.asObservable();
    });
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(), provideHttpClientTesting(), provideRouter([]),
        { provide: ToastService, useValue: toast },
        { provide: NotificationStream, useValue: stream },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => vi.useRealTimers());

  function flushInbox(items: AppNotification[], unread = items.length) {
    const req = http.expectOne((r) => r.url === `${NOTIF}/mine`);
    req.flush({ items, page: 0, size: 10, total: items.length, totalPages: 1 });
    http.expectOne(`${NOTIF}/unread-count`).flush({ count: unread });
    return req;
  }

  function create(items: AppNotification[], prefs = preferences()): ComponentFixture<NotificationsPage> {
    const fixture = TestBed.createComponent(NotificationsPage);
    fixture.detectChanges();
    http.expectOne(`${NOTIF}/preferences`).flush(prefs);
    flushInbox(items);
    fixture.detectChanges();
    return fixture;
  }

  it('loads my notifications and the unread counter, then marks one as read', () => {
    const fixture = create([notification('n1')]);
    expect(fixture.nativeElement.textContent).toContain('1 unread');

    const page = fixture.componentInstance;
    page.markRead(page.items()[0]);
    http.expectOne({ method: 'PATCH', url: `${NOTIF}/n1/read` }).flush({});
    expect(page.unread()).toBe(0);
    expect(page.items()[0].isRead).toBe(true);
  });

  it('reads the inbox and the live stream in the saved language', () => {
    const fixture = TestBed.createComponent(NotificationsPage);
    fixture.detectChanges();
    http.expectOne(`${NOTIF}/preferences`).flush(preferences({ language: 'en' }));

    expect(flushInbox([]).request.params.get('lang')).toBe('en');
    expect(stream.connect).toHaveBeenCalledWith('en');
  });

  it('still opens the inbox when the preferences cannot be read', () => {
    const fixture = TestBed.createComponent(NotificationsPage);
    fixture.detectChanges();
    http.expectOne(`${NOTIF}/preferences`).flush('down', { status: 503, statusText: 'Service Unavailable' });

    flushInbox([notification('n1')]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Title n1');
  });

  it('shows why an experience was rejected and how to fix it', () => {
    const fixture = create([notification('n1', {
      type: 'EXPERIENCE_REJECTED',
      details: [
        { rule: 'IMAGE_REQUIRED', severity: 'BLOCKING', field: 'images', message: 'No photo', suggestion: 'Add at least one photo' },
        { rule: 'PRICE_OUTLIER', severity: 'WARNING', field: 'price', message: 'Price far above the median', suggestion: null },
      ],
    })]);

    const findings: HTMLElement[] = Array.from(fixture.nativeElement.querySelectorAll('.vl-item'));
    expect(findings.length).toBe(2);
    expect(findings[0].classList.contains('vl-blocking')).toBe(true);
    expect(findings[0].textContent).toContain('Add at least one photo');
    expect(findings[1].classList.contains('vl-blocking')).toBe(false);
  });

  it('adds a notification received live on top of the list, once', () => {
    const fixture = create([notification('n1')]);
    const page = fixture.componentInstance;

    connections[0].next({ kind: 'connected', unread: 1, instance: 'replica-2' });
    expect(page.live()).toBe(true);
    const received = notification('n2', { type: 'EXPERIENCE_REJECTED' });
    connections[0].next({ kind: 'notification', notification: received });
    connections[0].next({ kind: 'notification', notification: received });
    fixture.detectChanges();

    expect(page.items().map((n) => n.id)).toEqual(['n2', 'n1']);
    expect(page.unread()).toBe(2);
    expect(page.fresh().has('n2')).toBe(true);
    expect(fixture.nativeElement.querySelector('.nt-live-on')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('.nt-new')?.textContent).toBe('New');
  });

  it('reconnects after the stream failed or was closed by the server', () => {
    vi.useFakeTimers();
    const page = create([]).componentInstance;
    connections[0].next({ kind: 'connected', unread: 0, instance: 'replica-1' });

    connections[0].error(new Error('replica stopped'));
    expect(page.live()).toBe(false);
    expect(stream.connect).toHaveBeenCalledTimes(1);
    vi.advanceTimersByTime(RECONNECT_DELAY_MS);
    expect(stream.connect).toHaveBeenCalledTimes(2);

    connections[1].next({ kind: 'connected', unread: 0, instance: 'replica-2' });
    expect(page.live()).toBe(true);
    connections[1].complete();
    expect(page.live()).toBe(false);
    vi.advanceTimersByTime(RECONNECT_DELAY_MS);
    expect(stream.connect).toHaveBeenCalledTimes(3);
  });

  it('saves the chosen language, then reloads the inbox and the stream in that language', () => {
    const page = create([], preferences({ language: 'fr', mutedTypes: ['EXPERIENCE_SUBMITTED'] })).componentInstance;

    page.setLanguage('en');

    const put = http.expectOne({ method: 'PUT', url: `${NOTIF}/preferences` });
    expect(put.request.body).toEqual({ language: 'en', mutedTypes: ['EXPERIENCE_SUBMITTED'] });
    put.flush(preferences({ language: 'en', mutedTypes: ['EXPERIENCE_SUBMITTED'] }));
    expect(flushInbox([]).request.params.get('lang')).toBe('en');
    expect(stream.connect).toHaveBeenLastCalledWith('en');
    expect(connections[0].observed).toBe(false);
  });

  it('silences a type and lists the types that are always delivered', () => {
    const fixture = create([], preferences({ language: 'fr' }));
    const page = fixture.componentInstance;
    const settings: HTMLButtonElement = Array.from<HTMLButtonElement>(fixture.nativeElement.querySelectorAll('button'))
      .find((b) => b.textContent?.includes('Settings'))!;
    settings.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('mat-checkbox').length).toBe(2);
    expect(fixture.nativeElement.querySelector('.nt-locked').textContent).toContain('experience rejected');

    page.toggleMuted('EXPERIENCE_SUBMITTED', true);
    const put = http.expectOne({ method: 'PUT', url: `${NOTIF}/preferences` });
    expect(put.request.body).toEqual({ language: 'fr', mutedTypes: ['EXPERIENCE_SUBMITTED'] });
    put.flush(preferences({ language: 'fr', mutedTypes: ['EXPERIENCE_SUBMITTED'] }));
    expect(toast.success).toHaveBeenCalledWith('Notification silenced');

    page.toggleMuted('EXPERIENCE_SUBMITTED', false);
    const undo = http.expectOne({ method: 'PUT', url: `${NOTIF}/preferences` });
    expect(undo.request.body.mutedTypes).toEqual([]);
    undo.flush(preferences({ language: 'fr' }));
  });
});
