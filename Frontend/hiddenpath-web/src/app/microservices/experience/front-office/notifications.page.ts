import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { RouterLink } from '@angular/router';
import { ExEmpty } from '../ui/ex-empty';
import { AppNotification } from '../data-access/models';
import { NotificationsApi } from '../data-access/notifications.api';

const EXPERIENCE_TYPES = new Set([
  'EXPERIENCE_SUBMITTED', 'EXPERIENCE_PUBLISHED', 'EXPERIENCE_REJECTED', 'EXPERIENCE_UNPUBLISHED',
  'EXPERIENCE_ARCHIVED', 'EXPERIENCE_DELETED',
]);

/** "My notifications": GET /notification-service/api/notifications/mine through the gateway only. */
@Component({
  selector: 'app-notifications',
  imports: [DatePipe, RouterLink, MatButtonModule, MatButtonToggleModule, MatIconModule, MatPaginatorModule, ExEmpty],
  template: `
    <div class="ex-page">
      <section class="ex-hero">
        <div class="ex-hero-row">
          <div>
            <span class="ex-kicker">Inbox</span>
            <h1 class="ex-hero-title">My notifications</h1>
            <p class="ex-muted" aria-live="polite">{{ unread() }} unread</p>
          </div>
          <button mat-stroked-button type="button" (click)="readAll()" [disabled]="unread() === 0">
            <mat-icon aria-hidden="true">done_all</mat-icon> Mark all as read
          </button>
        </div>
        <mat-button-toggle-group class="ex-segmented nt-filter" hideSingleSelectionIndicator [value]="filter()" (change)="setFilter($event.value)" aria-label="Filter notifications">
          <mat-button-toggle value="all">All</mat-button-toggle>
          <mat-button-toggle value="unread">Unread @if (unread() > 0) { <span class="ex-count">{{ unread() }}</span> }</mat-button-toggle>
        </mat-button-toggle-group>
      </section>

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
            <li class="ex-card-plain ex-lift nt-item" [class.nt-unread]="!n.isRead">
              <div class="ex-icon-tile ex-tone" [class]="'ex-tone-' + tone(n.type)"><mat-icon aria-hidden="true">{{ icon(n.type) }}</mat-icon></div>
              <div class="nt-text">
                <strong class="nt-title">@if (!n.isRead) { <span class="nt-dot" aria-hidden="true"></span><span class="nt-sr">Unread: </span> }{{ n.title }}</strong>
                <p>{{ n.message }}</p>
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
    .nt-filter { margin-top: 18px; position: relative; z-index: 1; }
    .nt-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 12px; }
    .nt-item { display: flex; gap: 16px; align-items: flex-start; padding: 18px 20px; position: relative; overflow: hidden; }
    .nt-text { flex: 1; min-width: 0; }
    .nt-title { display: inline-flex; align-items: center; gap: 8px; color: var(--ex-ink); }
    .nt-text p { margin: 4px 0; color: #344054; line-height: 1.5; }
    .nt-unread { background: linear-gradient(90deg, var(--ex-blue-soft), var(--ex-card) 40%); }
    .nt-unread::before { content: ""; position: absolute; left: 0; top: 0; bottom: 0; width: 4px; background: var(--ex-blue); }
    .nt-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--ex-blue); flex-shrink: 0; }
    .nt-sr { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class NotificationsPage implements OnInit {
  private readonly api = inject(NotificationsApi);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly size = 10;
  protected readonly skeletons = [1, 2, 3, 4];
  readonly items = signal<AppNotification[]>([]);
  readonly unread = signal(0);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly filter = signal<'all' | 'unread'>('all');

  ngOnInit(): void {
    this.load(0);
  }

  load(index: number): void {
    this.loading.set(true);
    this.error.set(false);
    this.api.mine({ page: index, size: this.size, isRead: this.filter() === 'unread' ? false : null })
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

  protected setFilter(value: 'all' | 'unread'): void {
    this.filter.set(value);
    this.load(0);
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
