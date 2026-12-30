import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { RouterLink } from '@angular/router';
import { defer, repeat, retry, Subscription, tap } from 'rxjs';
import { ToastService } from '@shared/ui/toast.service';
import { ExEmpty } from '../ui/ex-empty';
import { ViolationList } from '../ui/violation-list';
import { NotificationLanguage, NotificationPreferences } from '../data-access/insights.models';
import { AppNotification } from '../data-access/models';
import { NotificationStream, StreamEvent } from '../data-access/notification-stream';
import { NotificationsApi } from '../data-access/notifications.api';

const EXPERIENCE_TYPES = new Set([
  'EXPERIENCE_SUBMITTED', 'EXPERIENCE_PUBLISHED', 'EXPERIENCE_REJECTED', 'EXPERIENCE_UNPUBLISHED',
  'EXPERIENCE_ARCHIVED', 'EXPERIENCE_DELETED',
]);

const TYPE_LABEL: Record<string, string> = {
  EXPERIENCE_SUBMITTED: 'Experience submitted for review',
  EXPERIENCE_PUBLISHED: 'Experience published',
  EXPERIENCE_UNPUBLISHED: 'Experience withdrawn',
  EXPERIENCE_DELETED: 'Experience deleted',
  EXPERIENCE_REJECTED_REMINDER: 'Reminder of rejected experiences',
  EXPERIENCE_REJECTED: 'Experience rejected',
  EXPERIENCE_ARCHIVED: 'Experience archived',
  REVIEW_RECEIVED: 'Review received',
  TRUST_LEVEL_CHANGED: 'Trust level changed',
  ACCOUNT_STATUS_CHANGED: 'Account status changed',
};

/** Delay before the live stream is opened again after it closed or failed. */
export const RECONNECT_DELAY_MS = 5000;

/**
 * "My notifications": inbox (GET /mine), live updates (Server-Sent Events), reading language
 * and muted types (GET/PUT /preferences). Everything goes through the gateway.
 */
@Component({
  selector: 'app-notifications',
  imports: [
    DatePipe, RouterLink, MatButtonModule, MatButtonToggleModule, MatCheckboxModule, MatIconModule, MatPaginatorModule,
    ExEmpty, ViolationList,
  ],
  template: `
    <div class="ex-page">
      <section class="ex-hero">
        <div class="ex-hero-row">
          <div>
            <span class="ex-kicker">Inbox</span>
            <h1 class="ex-hero-title">My notifications</h1>
            <p class="ex-muted" aria-live="polite">
              {{ unread() }} unread
              <span class="nt-live" [class.nt-live-on]="live()" [attr.title]="instance() ? 'Connected to ' + instance() : null">
                <span class="nt-live-dot" aria-hidden="true"></span>{{ live() ? 'Live' : 'Reconnecting...' }}
              </span>
            </p>
          </div>
          <div class="nt-actions">
            <button mat-stroked-button type="button" (click)="settingsOpen.set(!settingsOpen())" [attr.aria-expanded]="settingsOpen()" aria-controls="nt-settings">
              <mat-icon aria-hidden="true">tune</mat-icon> Settings
            </button>
            <button mat-stroked-button type="button" (click)="readAll()" [disabled]="unread() === 0">
              <mat-icon aria-hidden="true">done_all</mat-icon> Mark all as read
            </button>
          </div>
        </div>
        <div class="nt-bar">
          <mat-button-toggle-group class="ex-segmented" hideSingleSelectionIndicator [value]="filter()" (change)="setFilter($event.value)" aria-label="Filter notifications">
            <mat-button-toggle value="all">All</mat-button-toggle>
            <mat-button-toggle value="unread">Unread @if (unread() > 0) { <span class="ex-count">{{ unread() }}</span> }</mat-button-toggle>
          </mat-button-toggle-group>
          <mat-button-toggle-group class="ex-segmented" hideSingleSelectionIndicator [value]="lang()" (change)="setLanguage($event.value)" aria-label="Language of the notifications">
            <mat-button-toggle value="fr">Français</mat-button-toggle>
            <mat-button-toggle value="en">English</mat-button-toggle>
          </mat-button-toggle-group>
        </div>
      </section>

      @if (settingsOpen()) {
        <section class="ex-panel ex-pad" id="nt-settings" aria-labelledby="nt-settings-title">
          <h2 class="ex-section-title" id="nt-settings-title">Quiet notifications</h2>
          <p class="ex-muted">A quiet notification is still kept in your inbox, already read and without a live alert.</p>
          @if (preferences(); as p) {
            <div class="nt-types">
              @for (type of p.mutableTypes; track type) {
                <mat-checkbox [checked]="p.mutedTypes.includes(type)" (change)="toggleMuted(type, $event.checked)" [disabled]="saving()">
                  {{ typeLabel(type) }}
                </mat-checkbox>
              }
            </div>
            <p class="nt-locked"><mat-icon aria-hidden="true">lock</mat-icon>
              Always delivered: {{ lockedLabels(p) }}.</p>
          } @else {
            <p class="ex-muted">Settings are unavailable for now.</p>
          }
        </section>
      }

      @if (loading()) {
        <div class="ex-skel-stack" role="status" aria-live="polite" aria-label="Loading notifications">
          @for (s of skeletons; track s) { <div class="ex-skel ex-skel-row"></div> }
        </div>
      } @else if (error()) {
        <div class="ex-state">
          <app-ex-empty icon="cloud_off" tone="error" title="Something went wrong" message="Notifications could not be loaded.">
            <button mat-flat-button type="button" (click)="load(page())"><mat-icon aria-hidden="true">refresh</mat-icon> Retry</button>
          </app-ex-empty>
        </div>
      } @else if (items().length === 0) {
        <div class="ex-state">
          <app-ex-empty icon="notifications_none" [title]="filter() === 'unread' ? 'No unread notification' : 'No notification yet'"
            message="You will be told here when one of your experiences is reviewed, published or archived." />
        </div>
      } @else {
        <ul class="nt-list ex-stagger" aria-label="Notifications">
          @for (n of items(); track n.id) {
            <li class="ex-card-plain ex-lift nt-item" [class.nt-unread]="!n.isRead" [class.nt-fresh]="fresh().has(n.id)">
              <div class="ex-icon-tile ex-tone" [class]="'ex-tone-' + tone(n.type)"><mat-icon aria-hidden="true">{{ icon(n.type) }}</mat-icon></div>
              <div class="nt-text">
                <strong class="nt-title">@if (!n.isRead) { <span class="nt-dot" aria-hidden="true"></span><span class="nt-sr">Unread: </span> }{{ n.title }}
                  @if (fresh().has(n.id)) { <span class="nt-new">New</span> }</strong>
                <p>{{ n.message }}</p>
                @if (n.details?.length) { <app-violation-list class="nt-details" [findings]="n.details!" /> }
                <small class="ex-muted">{{ n.createdAt | date: 'medium' }}</small>
                @if (isExperience(n) && n.referenceId) {
                  <a mat-button [routerLink]="['/app/experiences', n.referenceId]">Open the experience</a>
                }
              </div>
              @if (!n.isRead) {
                <button mat-icon-button type="button" (click)="markRead(n)" [attr.aria-label]="'Mark ' + n.title + ' as read'">
                  <mat-icon>mark_email_read</mat-icon>
                </button>
              }
            </li>
          }
        </ul>
        <mat-paginator class="ex-card-plain" [length]="total()" [pageSize]="size" [pageIndex]="page()" hidePageSize (page)="onPage($event)"
                       aria-label="Notification pages" />
      }
    </div>
  `,
  styles: `
    .nt-actions { display: flex; flex-wrap: wrap; gap: 8px; }
    .nt-bar { display: flex; flex-wrap: wrap; gap: 12px; justify-content: space-between; margin-top: 18px; position: relative; z-index: 1; }
    .nt-live { display: inline-flex; align-items: center; gap: 6px; margin-left: 10px; padding: 2px 10px; border-radius: 999px; font-size: 12px;
      font-weight: 600; background: var(--ex-slate-soft); color: var(--ex-slate-ink); }
    .nt-live-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--ex-slate); }
    .nt-live.nt-live-on { background: var(--ex-green-soft); color: var(--ex-green-ink); }
    .nt-live-on .nt-live-dot { background: var(--ex-green); animation: nt-pulse 1.6s ease-in-out infinite; }
    @keyframes nt-pulse { 50% { opacity: 0.35; } }
    @media (prefers-reduced-motion: reduce) { .nt-live-on .nt-live-dot { animation: none; } }
    .nt-types { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 2px 16px; margin: 8px 0; }
    .nt-locked { display: flex; align-items: center; gap: 6px; margin: 0; font-size: 13px; color: var(--ex-muted); }
    .nt-locked .mat-icon { font-size: 16px; width: 16px; height: 16px; flex-shrink: 0; }
    .nt-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 12px; }
    .nt-item { display: flex; gap: 16px; align-items: flex-start; padding: 18px 20px; position: relative; overflow: hidden; }
    .nt-text { flex: 1; min-width: 0; }
    .nt-title { display: inline-flex; align-items: center; gap: 8px; color: var(--ex-ink); }
    .nt-text p { margin: 4px 0; color: #344054; line-height: 1.5; }
    .nt-details { display: block; margin: 8px 0; }
    .nt-unread { background: linear-gradient(90deg, var(--ex-blue-soft), var(--ex-card) 40%); }
    .nt-unread::before { content: ""; position: absolute; left: 0; top: 0; bottom: 0; width: 4px; background: var(--ex-blue); }
    .nt-fresh { box-shadow: 0 0 0 2px var(--ex-green-soft), var(--ex-shadow); }
    .nt-new { padding: 1px 8px; border-radius: 999px; font-size: 11px; font-weight: 700; background: var(--ex-green-soft); color: var(--ex-green-ink); }
    .nt-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--ex-blue); flex-shrink: 0; }
    .nt-sr { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class NotificationsPage implements OnInit {
  private readonly api = inject(NotificationsApi);
  private readonly stream = inject(NotificationStream);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  private streamSubscription: Subscription | null = null;

  protected readonly size = 10;
  protected readonly skeletons = [1, 2, 3, 4];
  readonly items = signal<AppNotification[]>([]);
  readonly unread = signal(0);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly filter = signal<'all' | 'unread'>('all');

  /** Language of the texts: the saved preference, else the language of the browser. */
  readonly lang = signal<NotificationLanguage>(browserLanguage());
  readonly preferences = signal<NotificationPreferences | null>(null);
  protected readonly settingsOpen = signal(false);
  protected readonly saving = signal(false);
  /** true while the live stream is open. */
  readonly live = signal(false);
  /** Replica of notification-service that holds the live connection. */
  protected readonly instance = signal<string | null>(null);
  /** Notifications received live since the page was opened. */
  readonly fresh = signal<ReadonlySet<string>>(new Set());

  ngOnInit(): void {
    this.destroyRef.onDestroy(() => this.streamSubscription?.unsubscribe());
    this.api.preferences().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (p) => {
        this.preferences.set(p);
        if (p.language) { this.lang.set(p.language); }
        this.start();
      },
      // the inbox still works without the preferences
      error: () => this.start(),
    });
  }

  private start(): void {
    this.load(0);
    this.openStream();
  }

  load(index: number): void {
    this.loading.set(true);
    this.error.set(false);
    this.api.mine({ page: index, size: this.size, isRead: this.filter() === 'unread' ? false : null, lang: this.lang() })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (p) => {
          this.items.set(p.items);
          this.total.set(p.total);
          this.page.set(index);
          this.loading.set(false);
        },
        error: () => { this.loading.set(false); this.error.set(true); },
      });
    this.refreshCount();
  }

  private refreshCount(): void {
    this.api.unreadCount().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: (c) => this.unread.set(c.count) });
  }

  /** Opens the live stream in the current language and keeps it open (closed stream or network error: reconnect). */
  private openStream(): void {
    this.streamSubscription?.unsubscribe();
    this.live.set(false);
    // defer: every reconnection opens a new connection, in the language chosen at that moment
    this.streamSubscription = defer(() => this.stream.connect(this.lang())).pipe(
      tap({ error: () => this.live.set(false), complete: () => this.live.set(false) }),
      retry({ delay: RECONNECT_DELAY_MS }),
      repeat({ delay: RECONNECT_DELAY_MS }),
    ).subscribe((event) => this.onStreamEvent(event));
  }

  private onStreamEvent(event: StreamEvent): void {
    if (event.kind === 'connected') {
      this.live.set(true);
      this.instance.set(event.instance);
      this.unread.set(event.unread);
      return;
    }
    const received = event.notification;
    if (this.items().some((n) => n.id === received.id)) { return; }
    this.fresh.update((set) => new Set(set).add(received.id));
    this.unread.update((count) => count + 1);
    this.total.update((count) => count + 1);
    // the newest notification belongs to the first page only
    if (this.page() === 0) {
      this.items.update((list) => [received, ...list].slice(0, this.size));
    }
  }

  protected setFilter(value: 'all' | 'unread'): void {
    this.filter.set(value);
    this.load(0);
  }

  /** Saves the language, then reloads the inbox and the live stream in that language. */
  setLanguage(value: NotificationLanguage): void {
    if (value === this.lang()) { return; }
    this.lang.set(value);
    this.save(value, this.preferences()?.mutedTypes ?? []);
    this.load(0);
    this.openStream();
  }

  toggleMuted(type: string, muted: boolean): void {
    const current = this.preferences()?.mutedTypes ?? [];
    const next = muted ? [...new Set([...current, type])] : current.filter((t) => t !== type);
    this.save(this.lang(), next, muted ? 'Notification silenced' : 'Notification enabled again');
  }

  private save(language: NotificationLanguage, mutedTypes: string[], message?: string): void {
    this.saving.set(true);
    this.api.savePreferences(language, mutedTypes).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (p) => {
        this.preferences.set(p);
        this.saving.set(false);
        if (message) { this.toast.success(message); }
      },
      error: () => this.saving.set(false),
    });
  }

  markRead(n: AppNotification): void {
    this.api.markRead(n.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      this.items.update((list) => list.map((x) => (x.id === n.id ? { ...x, isRead: true } : x)));
      this.unread.update((c) => Math.max(0, c - 1));
    });
  }

  protected readAll(): void {
    this.api.readAll().pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      this.items.update((list) => list.map((x) => ({ ...x, isRead: true })));
      this.unread.set(0);
    });
  }

  protected onPage(e: PageEvent): void {
    this.load(e.pageIndex);
  }

  protected isExperience(n: AppNotification): boolean {
    return EXPERIENCE_TYPES.has(n.type);
  }

  protected typeLabel(type: string): string {
    return TYPE_LABEL[type] ?? type;
  }

  protected lockedLabels(p: NotificationPreferences): string {
    return p.alwaysDeliveredTypes.map((type) => this.typeLabel(type).toLowerCase()).join(', ');
  }

  /** Colour of the icon tile, same tones as the status badges. */
  protected tone(type: string): string {
    switch (type) {
      case 'EXPERIENCE_PUBLISHED': return 'green';
      case 'EXPERIENCE_REJECTED':
      case 'EXPERIENCE_REJECTED_REMINDER':
      case 'EXPERIENCE_DELETED': return 'rose';
      case 'EXPERIENCE_ARCHIVED':
      case 'EXPERIENCE_UNPUBLISHED': return 'violet';
      case 'EXPERIENCE_SUBMITTED': return 'amber';
      default: return 'blue';
    }
  }

  protected icon(type: string): string {
    switch (type) {
      case 'EXPERIENCE_PUBLISHED': return 'check_circle';
      case 'EXPERIENCE_REJECTED':
      case 'EXPERIENCE_REJECTED_REMINDER': return 'report';
      case 'EXPERIENCE_ARCHIVED':
      case 'EXPERIENCE_UNPUBLISHED': return 'archive';
      case 'EXPERIENCE_DELETED': return 'delete';
      case 'EXPERIENCE_SUBMITTED': return 'send';
      default: return 'notifications';
    }
  }
}

function browserLanguage(): NotificationLanguage {
  return typeof navigator !== 'undefined' && navigator.language?.toLowerCase().startsWith('en') ? 'en' : 'fr';
}
