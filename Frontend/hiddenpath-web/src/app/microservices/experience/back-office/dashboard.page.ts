import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { catchError, forkJoin, Observable, of, Subscription } from 'rxjs';
import { PageHeader } from '@shared/ui/page-header';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { NotificationStats, OutboxStats, ResilienceState } from '../data-access/insights.models';
import { Experience, ExperienceStatus } from '../data-access/models';
import { NOTIFICATION_TYPE_LABEL } from '../data-access/notification-labels';
import { OperationsApi } from '../data-access/operations.api';
import { ALL_STATUSES, STATUS_LABEL } from '../data-access/status';

type Tone = 'green' | 'amber' | 'rose' | 'slate';

interface Health {
  name: string;
  icon: string;
  tone: Tone;
  state: string;
  /** What it means for the people who use the site. */
  text: string;
  /** Shown in the list but not reported as a problem. */
  quiet?: boolean;
}

interface Bar {
  label: string;
  tone: string;
  value: number;
}

/** A message normally leaves within seconds: past this delay the administrator is told. */
const LATE_AFTER_SECONDS = 60;

const TONE: Record<ExperienceStatus, string> = {
  DRAFT: 'slate', PENDING_REVIEW: 'amber', PUBLISHED: 'green', REJECTED: 'rose', ARCHIVED: 'violet',
};

/** What stops working, in everyday words, when a service called by experience-service is down. */
const SERVICES: Record<string, { name: string; icon: string; ok: string; down: string; downTone: Tone }> = {
  'user-reputation-service': {
    name: 'Guide ratings', icon: 'star', ok: 'Ratings can be read.',
    down: 'Guides cannot submit an experience until ratings are back.', downTone: 'rose',
  },
  'guide-service': {
    name: 'Guide profiles', icon: 'badge', ok: 'Profiles and availability can be read.',
    down: 'The availability of guides cannot be checked for now.', downTone: 'amber',
  },
};

const UNKNOWN = { tone: 'slate' as const, state: 'Unknown', text: 'The state could not be read. Try Refresh in a moment.' };

/** Home of the administrator: is everything fine, what is waiting, what happened. No technical term. */
@Component({
  selector: 'app-experience-dashboard',
  imports: [DatePipe, DecimalPipe, RouterLink, MatButtonModule, MatIconModule, PageHeader],
  template: `
    <div class="ex-page">
      <app-page-header title="Dashboard" subtitle="Experiences and notifications at a glance">
        @if (updatedAt(); as at) { <span class="ex-muted db-time">Updated at {{ at | date: 'HH:mm' }}</span> }
        <button mat-stroked-button type="button" (click)="refresh()" [disabled]="loading()"><mat-icon aria-hidden="true">refresh</mat-icon> Refresh</button>
      </app-page-header>

      @if (!updatedAt()) {
        <div class="ex-skel-stack" role="status" aria-label="Loading the dashboard">
          <div class="ex-skel ex-skel-head"></div><div class="ex-skel ex-skel-side"></div>
        </div>
      } @else {
        <section [class]="'ex-callout db-banner ex-tone-' + overall().tone" role="status">
          <span class="ex-icon-tile"><mat-icon aria-hidden="true">{{ overall().icon }}</mat-icon></span>
          <div>
            <h2 class="db-headline">{{ overall().title }}</h2>
            @for (p of problems(); track p) { <p>{{ p }}</p> } @empty { <p>No problem has been detected.</p> }
            @if ((outbox()?.failed ?? 0) > 0) {
              <button mat-flat-button type="button" class="db-again" (click)="sendAgain()" [disabled]="sending()"><mat-icon aria-hidden="true">send</mat-icon> Send again</button>
            }
          </div>
        </section>

        <ul class="db-cards" aria-label="Key figures">
          @for (c of cards(); track c.label) {
            <li class="ex-panel db-card">
              <span [class]="'ex-icon-tile ex-tone ex-tone-' + c.tone"><mat-icon aria-hidden="true">{{ c.icon }}</mat-icon></span>
              <span class="db-value" [class.db-none]="c.value === null">{{ c.value === null ? 'Unavailable' : (c.value | number) }}</span>
              <span class="db-label">{{ c.label }}</span>
              <span class="ex-muted">{{ c.hint }}</span>
            </li>
          }
        </ul>

        <div class="db-two">
          <section class="ex-panel ex-pad" aria-labelledby="db-todo">
            <h2 class="ex-section-title" id="db-todo">To review</h2>
            @if (pending(); as p) {
              <ul class="db-list">
                @for (e of p; track e.id) {
                  <li><a [routerLink]="['/app/experiences', e.id]">{{ e.title }}</a><span class="ex-muted">{{ e.city }}</span></li>
                } @empty { <li class="ex-muted">Nothing is waiting. You are up to date.</li> }
              </ul>
              <a mat-stroked-button routerLink="/admin/experiences">Open moderation</a>
            } @else { <p class="ex-muted">This list could not be loaded.</p> }
          </section>

          <section class="ex-panel ex-pad" aria-labelledby="db-health">
            <h2 class="ex-section-title" id="db-health">Is everything working?</h2>
            <ul class="db-list">
              @for (h of health(); track h.name) {
                <li class="db-health">
                  <mat-icon aria-hidden="true">{{ h.icon }}</mat-icon>
                  <span class="db-grow"><strong>{{ h.name }}</strong><span class="ex-muted">{{ h.text }}</span></span>
                  <span [class]="'db-state db-' + h.tone">{{ h.state }}</span>
                </li>
              }
            </ul>
          </section>

          <section class="ex-panel ex-pad" aria-labelledby="db-status">
            <h2 class="ex-section-title" id="db-status">All experiences by status</h2>
            @if (statusBars(); as rows) {
              <ul class="db-list">
                @for (b of rows; track b.label) {
                  <li class="db-bar"><span>{{ b.label }}</span><strong>{{ b.value | number }}</strong>
                    <span class="db-track" aria-hidden="true"><span [class]="'db-fill ex-tone-' + b.tone" [style.width.%]="b.percent"></span></span></li>
                }
              </ul>
            } @else { <p class="ex-muted">These figures could not be loaded.</p> }
          </section>

          <section class="ex-panel ex-pad" aria-labelledby="db-notif">
            <h2 class="ex-section-title" id="db-notif">Notifications sent to users</h2>
            @if (stats(); as s) {
              @if (readPercent() !== null) { <p class="ex-muted db-read">{{ readPercent() }}% have been read, {{ s.unread | number }} still unread.</p> }
              <ul class="db-list">
                @for (b of typeBars(); track b.label) {
                  <li class="db-bar"><span>{{ b.label }}</span><strong>{{ b.value | number }}</strong>
                    <span class="db-track" aria-hidden="true"><span class="db-fill ex-tone-blue" [style.width.%]="b.percent"></span></span></li>
                } @empty { <li class="ex-muted">No notification yet.</li> }
              </ul>
            } @else { <p class="ex-muted">These figures could not be loaded.</p> }
          </section>
        </div>

        <p class="ex-muted">For the IT team: <a class="db-tools" routerLink="/admin/experiences/operations">technical tools</a></p>
      }
    </div>
  `,
  styles: `
    .db-time { align-self: center; }
    .db-headline { margin: 0; font: 600 18px/1.4 Roboto, sans-serif; color: var(--ex-ink); }
    .db-again { margin-top: 12px; }
    .db-cards { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 20px; }
    .db-card { display: flex; flex-direction: column; gap: 4px; padding: 20px; }
    .db-value { margin-top: 10px; font-size: 28px; font-weight: 700; line-height: 1.2; color: var(--ex-ink); font-variant-numeric: tabular-nums; }
    .db-value.db-none { font-size: 18px; color: var(--ex-muted); }
    .db-label { font-size: 15px; font-weight: 600; color: var(--ex-ink); }
    .db-two { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px; }
    .db-list { list-style: none; margin: 0 0 14px; padding: 0; font-size: 14px; color: var(--ex-ink); }
    .db-list li { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 10px 0; }
    .db-list li + li { border-top: 1px solid var(--ex-border); }
    .db-list a, .db-tools { color: var(--ex-blue-ink); font-weight: 600; overflow-wrap: anywhere; }
    .db-health .mat-icon { color: var(--ex-muted); flex-shrink: 0; }
    .db-grow { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
    .db-state { flex-shrink: 0; padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; background: var(--ex-slate-soft); color: var(--ex-slate-ink); }
    .db-green { background: var(--ex-green-soft); color: var(--ex-green-ink); }
    .db-amber { background: var(--ex-amber-soft); color: var(--ex-amber-ink); }
    .db-rose { background: var(--ex-rose-soft); color: var(--ex-rose-ink); }
    .db-list .db-bar { flex-wrap: wrap; row-gap: 6px; }
    .db-track { flex: 0 0 100%; height: 8px; border-radius: 999px; background: var(--ex-soft); overflow: hidden; }
    .db-fill { display: block; height: 100%; border-radius: 999px; background: var(--tone); }
    .db-read { margin-bottom: 6px; }
    @media (max-width: 1000px) { .db-cards { grid-template-columns: repeat(2, minmax(0, 1fr)); } .db-two { grid-template-columns: minmax(0, 1fr); } }
    @media (max-width: 480px) { .db-cards { gap: 12px; } .db-card { padding: 14px; } }
  `,
})
export class AdminDashboardPage implements OnInit {
  private readonly experiences = inject(ExperiencesApi);
  private readonly operations = inject(OperationsApi);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  private running?: Subscription;

  readonly loading = signal(false);
  readonly sending = signal(false);
  readonly updatedAt = signal<Date | null>(null);
  readonly pending = signal<Experience[] | null>(null);
  /** null = this figure could not be read; it is never shown as 0. */
  readonly counts = signal<Partial<Record<ExperienceStatus, number | null>>>({});
  readonly outbox = signal<OutboxStats | null>(null);
  readonly resilience = signal<ResilienceState | null>(null);
  readonly stats = signal<NotificationStats | null>(null);

  readonly cards = computed(() => [
    { label: 'Waiting for review', hint: 'Experiences to accept or refuse', icon: 'fact_check', tone: 'amber', value: this.count('PENDING_REVIEW') },
    { label: 'Published', hint: 'Visible to travellers', icon: 'public', tone: 'green', value: this.count('PUBLISHED') },
    { label: 'Rejected', hint: 'To be corrected by the guide', icon: 'block', tone: 'rose', value: this.count('REJECTED') },
    { label: 'Notifications sent', hint: 'Since the beginning', icon: 'notifications', tone: 'blue', value: this.stats()?.total ?? null },
  ]);

  readonly statusBars = computed(() => {
    const rows: Bar[] = [];
    for (const s of ALL_STATUSES) {
      const value = this.count(s);
      if (value === null) { return null; }
      rows.push({ label: STATUS_LABEL[s], tone: TONE[s], value });
    }
    return withPercent(rows);
  });

  readonly typeBars = computed(() => {
    const totals = new Map<string, number>();
    for (const t of this.stats()?.byType ?? []) {
      const label = NOTIFICATION_TYPE_LABEL[t.type] ?? 'Other';
      totals.set(label, (totals.get(label) ?? 0) + t.total);
    }
    return withPercent([...totals].map(([label, value]) => ({ label, tone: 'blue', value })).sort((a, b) => b.value - a.value));
  });

  readonly readPercent = computed(() => {
    const s = this.stats();
    return s && s.total > 0 ? Math.floor(((s.total - s.unread) / s.total) * 100) : null;
  });

  readonly health = computed<Health[]>(() => [...this.serviceHealth(), this.sendingHealth(), this.receptionHealth()]);

  readonly problems = computed(() => {
    const list = this.health().filter((h) => h.tone !== 'green' && !h.quiet).map((h) => `${h.name}: ${h.text}`);
    if (Object.values(this.counts()).some((v) => v === null)) { list.push('Experiences: some figures could not be loaded.'); }
    if ((this.resilience()?.activeFaults.length ?? 0) > 0) { list.push('A test breakdown was switched on by the IT team. It stops by itself.'); }
    return list;
  });

  readonly overall = computed<{ tone: Tone; icon: string; title: string }>(() => {
    if (this.health().some((h) => h.tone === 'rose')) { return { tone: 'rose', icon: 'error', title: 'There is a problem' }; }
    if (this.problems().length > 0) { return { tone: 'amber', icon: 'warning', title: 'Something needs attention' }; }
    return { tone: 'green', icon: 'check_circle', title: 'Everything is working' };
  });

  ngOnInit(): void { this.refresh(); }

  refresh(): void {
    this.running?.unsubscribe();
    this.loading.set(true);
    const others = ALL_STATUSES.filter((s) => s !== 'PENDING_REVIEW');
    this.running = forkJoin({
      pending: orNull(this.experiences.search({ status: 'PENDING_REVIEW', page: 0, size: 5, sort: 'title,asc' })),
      others: forkJoin(others.map((status) => orNull(this.experiences.search({ status, page: 0, size: 1 })))),
      outbox: orNull(this.operations.outboxStats()),
      resilience: orNull(this.operations.resilienceState()),
      stats: orNull(this.operations.notificationStats()),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe((r) => {
      const counts: Partial<Record<ExperienceStatus, number | null>> = { PENDING_REVIEW: r.pending?.totalElements ?? null };
      others.forEach((s, i) => (counts[s] = r.others[i]?.totalElements ?? null));
      this.counts.set(counts);
      this.pending.set(r.pending?.content ?? null);
      this.outbox.set(r.outbox);
      this.resilience.set(r.resilience);
      this.stats.set(r.stats);
      this.updatedAt.set(new Date());
      this.loading.set(false);
    });
  }

  sendAgain(): void {
    this.sending.set(true);
    this.operations.retryFailed().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (r) => {
        this.sending.set(false);
        this.toast.success(r.requeued === 1 ? '1 message will be sent again' : `${r.requeued} messages will be sent again`);
        this.refresh();
      },
      error: () => this.sending.set(false),
    });
  }

  private count(status: ExperienceStatus): number | null { return this.counts()[status] ?? null; }

  private serviceHealth(): Health[] {
    const r = this.resilience();
    return Object.entries(SERVICES).map(([id, s]): Health => {
      const base = { name: s.name, icon: s.icon };
      const b = r?.circuitBreakers.find((x) => x.service === id);
      if (!b) { return { ...base, ...UNKNOWN }; }
      if (r?.availableInstances?.[id] === 0) { return { ...base, tone: s.downTone, state: 'Stopped', text: s.down }; }
      if (b.state === 'OPEN' || b.state === 'FORCED_OPEN') { return { ...base, tone: s.downTone, state: 'Not responding', text: s.down }; }
      if (b.state === 'HALF_OPEN') { return { ...base, tone: 'slate', state: 'Recovering', text: 'It is back. The next request will confirm it.', quiet: true }; }
      if (b.failedCalls > 0 && b.failedCalls * 2 >= b.bufferedCalls) { return { ...base, tone: 'amber', state: 'Unstable', text: 'Several recent requests failed.' }; }
      return { ...base, tone: 'green', state: 'Working', text: s.ok };
    });
  }

  private sendingHealth(): Health {
    const o = this.outbox();
    const base = { name: 'Sending messages', icon: 'send' };
    if (!o) { return { ...base, ...UNKNOWN }; }
    if (o.failed > 0) {
      return { ...base, tone: 'rose', state: 'Problem', text: `${o.failed} ${o.failed === 1 ? 'message was' : 'messages were'} not sent. Some users may not have been informed.` };
    }
    if (o.pending > 0 && o.oldestPendingAgeSeconds > LATE_AFTER_SECONDS) {
      return { ...base, tone: 'amber', state: 'Late', text: `${o.pending} ${o.pending === 1 ? 'message is' : 'messages are'} waiting. The system keeps trying to send.` };
    }
    return { ...base, tone: 'green', state: 'Working', text: 'Messages leave normally.' };
  }

  private receptionHealth(): Health {
    const consumers = this.stats()?.replica.consumers;
    const base = { name: 'Notifications', icon: 'notifications' };
    if (!consumers) { return { ...base, ...UNKNOWN }; }
    return consumers.length > 0 && consumers.every((c) => c.connected)
      ? { ...base, tone: 'green', state: 'Working', text: 'Users receive their notifications.' }
      : { ...base, tone: 'amber', state: 'Late', text: 'New notifications may arrive late.' };
  }
}

function orNull<T>(source: Observable<T>): Observable<T | null> {
  return source.pipe(catchError(() => of(null)));
}

/** Width of each bar relative to the largest one. */
function withPercent(rows: Bar[]): (Bar & { percent: number })[] {
  const max = Math.max(1, ...rows.map((r) => r.value));
  return rows.map((r) => ({ ...r, percent: (r.value / max) * 100 }));
}
