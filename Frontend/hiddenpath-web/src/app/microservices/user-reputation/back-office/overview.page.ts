import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { forkJoin, map, of, switchMap, tap } from 'rxjs';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { StatusChip } from '@shared/ui/status-chip';
import { AuthService } from '@core/auth/auth.service';
import { UsersApi } from '../data-access/users.api';
import { ReportsApi } from '../data-access/reports.api';
import { ReviewsApi } from '../data-access/reviews.api';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { AppealsApi } from '../data-access/appeals.api';
import { Report, Review, UserStatus } from '../data-access/models';
import { label, reportStatusTone, TRUST_LEVELS } from '../data-access/levels';
import { StatCard, Tone } from '../ui/stat-card';
import { DonutChart, DonutSlice } from '../ui/donut-chart';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';
import { TRUST_LEVEL_COLORS } from '../ui/level-badges';
import { ReportDecisionDialog } from './report-decision-dialog';

interface Kpi { icon: string; label: string; value: number | null; tone: Tone; link: string; queryParams?: Record<string, string>; hint?: string; }
interface FeedItem { icon: string; text: string; sub: string; date: string; tone: Tone; }

@Component({
  selector: 'app-reputation-overview',
  imports: [DatePipe, RouterLink, MatIconModule, MatButtonModule, StatusChip, StatCard, DonutChart, EmptyIllustration, Unavailable],
  template: `
    <div class="ur-page">
      <section class="ur-hero hero">
        <div class="hello">
          <span class="ur-kicker">{{ today | date: 'EEEE d MMMM' }}</span>
          <h1>{{ greeting() }}, {{ firstName() }}</h1>
          <p>
            @if (error()) { The moderation overview could not be loaded. }
            @else if (attention() === null) { Loading the moderation overview… }
            @else if (attention() === 0) { Everything is calm. No report, guide application or appeal is waiting. }
            @else { <b>{{ attention() }}</b> item{{ attention() === 1 ? '' : 's' }} need your attention today. }
          </p>
        </div>
        <div class="hero-actions">
          <a mat-flat-button routerLink="/admin/reputation/reports" [queryParams]="{ status: 'PENDING' }"><mat-icon>flag</mat-icon> Review reports</a>
          <a mat-stroked-button routerLink="/admin/reputation/guide-applications"><mat-icon>badge</mat-icon> Applications</a>
        </div>
      </section>

      @if (error()) {
        <div class="ur-card"><app-unavailable title="Moderation overview unavailable" service="reputation" [error]="error()" (retry)="load()" /></div>
      } @else {
      <div class="kpis">
        @for (k of kpis(); track k.label) {
          @if (k.value === null) { <div class="ur-skel" style="height: 142px"></div> }
          @else {
            <app-stat-card [icon]="k.icon" [label]="k.label" [value]="k.value" [tone]="k.tone" [hint]="k.hint"
                           [link]="k.link" [queryParams]="k.queryParams ?? null" />
          }
        }
      </div>

      <div class="ur-grid-12">
        <section class="ur-card ur-pad ur-span-5">
          <div class="ur-card-head"><h2 class="ur-title">Trust levels</h2><span class="ur-muted">guides and travelers</span></div>
          @if (trustDist(); as d) { <app-donut-chart [slices]="d" caption="USERS" ariaLabel="Users per trust level" /> }
          @else { <div class="ur-skel" style="height: 168px"></div> }
        </section>

        <section class="ur-card ur-pad ur-span-7">
          <div class="ur-card-head"><h2 class="ur-title">Recent activity</h2><a mat-button routerLink="/admin/reputation/reviews">All reviews</a></div>
          @if (!feedLoaded()) {
            @for (_ of [1, 2, 3, 4]; track $index) { <div class="ur-skel" style="height: 44px; margin-bottom: 10px"></div> }
          } @else if (feed().length === 0) {
            <app-empty icon="history" title="No activity yet" message="New reviews and reports will show up here." />
          } @else {
            <ol class="timeline ur-stagger">
              @for (item of feed(); track $index) {
                <li [class]="'ur-tone-' + item.tone">
                  <span class="ur-icon-tile small"><mat-icon>{{ item.icon }}</mat-icon></span>
                  <div class="t-body">
                    <span class="t-text">{{ item.text }}</span>
                    <span class="ur-muted">{{ item.sub }}{{ item.sub ? ' · ' : '' }}{{ item.date | date: 'd MMM, HH:mm' }}</span>
                  </div>
                </li>
              }
            </ol>
          }
        </section>

        <section class="ur-card ur-span-8 queue">
          <div class="ur-card-head ur-pad head"><h2 class="ur-title">Moderation queue</h2>
            <a mat-button routerLink="/admin/reputation/reports">Open reports</a></div>
          @if (!feedLoaded()) {
            <div class="ur-pad"><div class="ur-skel" style="height: 120px"></div></div>
          } @else if (latestReports().length) {
            <ul class="queue-list">
              @for (r of latestReports(); track r.id) {
                <li (click)="open(r)" (keydown.enter)="open(r)" tabindex="0">
                  <span class="ur-icon-tile" [class]="r.targetType === 'USER' ? 'ur-tone-orange' : 'ur-tone-violet'">
                    <mat-icon>{{ r.targetType === 'USER' ? 'person' : 'rate_review' }}</mat-icon></span>
                  <div class="q-body">
                    <span class="q-title">{{ r.reason }}</span>
                    <span class="ur-muted">{{ r.targetType === 'USER' ? 'User' : 'Review' }} · {{ r.createdAt | date: 'd MMM y, HH:mm' }}</span>
                  </div>
                  <app-status-chip [value]="r.status" [label]="pretty(r.status)" [tone]="reportTone(r.status)" />
                  <mat-icon class="chev">chevron_right</mat-icon>
                </li>
              }
            </ul>
          } @else {
            <app-empty icon="verified" title="Inbox zero" message="No pending report. Nice work keeping HiddenPath safe." />
          }
        </section>

        <section class="ur-span-4 actions ur-stagger">
          @for (a of quickActions; track a.label) {
            <a class="ur-card ur-lift action" [class]="'ur-tone-' + a.tone" [routerLink]="a.link" [queryParams]="a.queryParams ?? {}">
              <span class="ur-icon-tile"><mat-icon>{{ a.icon }}</mat-icon></span>
              <span class="a-text"><b>{{ a.label }}</b><span class="ur-muted">{{ a.sub }}</span></span>
              <mat-icon class="chev">arrow_forward</mat-icon>
            </a>
          }
        </section>
      </div>
      }
    </div>
  `,
  styles: `
    .hero { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 20px; }
    .hello h1 { margin: 6px 0 4px; font-size: 28px; font-weight: 700; letter-spacing: -0.02em; color: #101828; }
    .hello p { margin: 0; color: #475467; }
    .hero-actions { display: flex; gap: 10px; flex-wrap: wrap; position: relative; z-index: 1; }
    .kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(170px, 1fr)); gap: 16px; }
    .timeline { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 4px; position: relative; }
    .timeline li { display: flex; align-items: center; gap: 12px; padding: 8px; border-radius: 12px; }
    .timeline li:hover { background: #f8f9fb; }
    .small { width: 34px; height: 34px; border-radius: 10px; }
    .small mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .t-body, .q-body, .a-text { display: flex; flex-direction: column; gap: 2px; min-width: 0; flex: 1; }
    .t-text, .q-title { font-size: 14px; font-weight: 500; color: #101828; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .queue { overflow: hidden; }
    .head { margin: 0; padding-bottom: 8px; }
    .queue-list { list-style: none; margin: 0; padding: 0 12px 12px; }
    .queue-list li { display: flex; align-items: center; gap: 14px; padding: 12px; border-radius: 14px; cursor: pointer; transition: background .15s ease; }
    .queue-list li:hover, .queue-list li:focus-visible { background: #f5f7ff; outline: none; }
    .chev { color: #98a2b3; }
    .actions { display: flex; flex-direction: column; gap: 12px; }
    .action { display: flex; align-items: center; gap: 14px; padding: 16px 18px; text-decoration: none; color: inherit; }
    .action b { font-weight: 600; font-size: 14px; color: #101828; }
    .action:hover .chev { color: var(--tone); }
  `,
})
export class OverviewPage implements OnInit {
  private readonly users = inject(UsersApi);
  private readonly reportsApi = inject(ReportsApi);
  private readonly reviewsApi = inject(ReviewsApi);
  private readonly applicationsApi = inject(GuideApplicationsApi);
  private readonly appealsApi = inject(AppealsApi);
  private readonly dialog = inject(MatDialog);
  private readonly auth = inject(AuthService);
  protected readonly reportTone = reportStatusTone;
  protected readonly today = new Date();

  protected readonly error = signal<unknown>(null);
  protected readonly feedLoaded = signal(false);
  /** null until the call that gives the number has answered: each card appears on its own. */
  private readonly userCounts = signal<{ total: number; active: number; suspended: number; banned: number } | null>(null);
  private readonly pending = signal<number | null>(null);
  private readonly applications = signal<number | null>(null);
  private readonly appeals = signal<number | null>(null);

  protected readonly attention = computed(() => {
    const [p, a, s] = [this.pending(), this.applications(), this.appeals()];
    return p === null || a === null || s === null ? null : p + a + s;
  });

  protected readonly kpis = computed<Kpi[]>(() => {
    const u = this.userCounts();
    const base = '/admin/reputation';
    const activePct = u?.total ? Math.round((u.active / u.total) * 100) : 0;
    return [
      { icon: 'group', label: 'Total users', value: u && u.total, tone: 'blue', link: `${base}/users` },
      { icon: 'verified_user', label: 'Active users', value: u && u.active, tone: 'green', link: `${base}/users`, queryParams: { status: 'ACTIVE' }, hint: `${activePct}% of all users` },
      { icon: 'flag', label: 'Pending reports', value: this.pending(), tone: 'amber', link: `${base}/reports`, queryParams: { status: 'PENDING' }, hint: this.pending() ? 'Needs review' : undefined },
      { icon: 'badge', label: 'Guide applications', value: this.applications(), tone: 'violet', link: `${base}/guide-applications`, hint: this.applications() ? 'Waiting for you' : undefined },
      { icon: 'gavel', label: 'Suspension appeals', value: this.appeals(), tone: 'amber', link: `${base}/appeals`, hint: this.appeals() ? 'Waiting for you' : undefined },
      { icon: 'person_off', label: 'Suspended', value: u && u.suspended, tone: 'orange', link: `${base}/users`, queryParams: { status: 'SUSPENDED' } },
      { icon: 'block', label: 'Banned', value: u && u.banned, tone: 'rose', link: `${base}/users`, queryParams: { status: 'BANNED' } },
    ];
  });

  protected readonly trustDist = signal<DonutSlice[] | null>(null);
  protected readonly latestReports = signal<Report[]>([]);
  private readonly latestReviews = signal<Review[]>([]);
  private readonly resolvedReports = signal<Report[]>([]);

  protected readonly quickActions: { icon: string; label: string; sub: string; tone: Tone; link: string; queryParams?: Record<string, string> }[] = [
    { icon: 'flag', label: 'Pending reports', sub: 'Confirm or reject', tone: 'amber', link: '/admin/reputation/reports', queryParams: { status: 'PENDING' } },
    { icon: 'person_off', label: 'Suspended users', sub: 'Lift or ban', tone: 'orange', link: '/admin/reputation/users', queryParams: { status: 'SUSPENDED' } },
    { icon: 'rate_review', label: 'All reviews', sub: 'Search and moderate', tone: 'violet', link: '/admin/reputation/reviews' },
  ];

  protected readonly firstName = computed(() => this.auth.displayName().split(' ')[0] || 'admin');
  protected readonly greeting = computed(() => {
    const h = this.today.getHours();
    return h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening';
  });

  protected readonly feed = computed<FeedItem[]>(() => {
    const items: FeedItem[] = [];
    for (const r of this.latestReviews()) {
      items.push({ icon: 'star', text: `${r.authorName} rated a guide ${r.rating}★`, sub: r.comment?.slice(0, 60) ?? '', date: r.createdAt, tone: 'amber' });
    }
    for (const r of this.latestReports()) {
      items.push({ icon: 'flag', text: `New report: ${r.reason}`, sub: r.targetType === 'USER' ? 'User' : 'Review', date: r.createdAt, tone: 'rose' });
    }
    for (const r of this.resolvedReports()) {
      items.push({ icon: 'check_circle', text: `Report confirmed: ${r.reason}`, sub: '', date: r.resolvedAt ?? r.createdAt, tone: 'green' });
    }
    return items.sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime()).slice(0, 6);
  });

  protected pretty(v: string): string { return label(v); }

  ngOnInit(): void { this.load(); }

  /** 6 calls. The page needs all of them, so the first one that fails replaces it with the unavailable card. */
  load(): void {
    this.error.set(null);
    const error = (e: unknown) => this.error.set(e);

    this.users.list({ size: 200 }).pipe(switchMap((p) => {
      const counts = new Map(TRUST_LEVELS.map((t) => [t.level, 0]));
      for (const u of p.content) counts.set(u.trustLevel, (counts.get(u.trustLevel) ?? 0) + 1);
      this.trustDist.set(TRUST_LEVELS.map((t) => ({ label: label(t.level), value: counts.get(t.level) ?? 0, color: TRUST_LEVEL_COLORS[t.level] })));

      // every user is in the answer: count here instead of asking once per status
      const complete = p.content.length >= p.totalElements;
      const count = (status: UserStatus) => complete
        ? of(p.content.filter((u) => u.status === status).length)
        : this.users.list({ status, size: 1 }).pipe(map((x) => x.totalElements));
      return forkJoin({ total: of(p.totalElements), active: count('ACTIVE'), suspended: count('SUSPENDED'), banned: count('BANNED') });
    })).subscribe({ next: (c) => this.userCounts.set(c), error });

    this.applicationsApi.list({ status: 'PENDING', size: 1 }).subscribe({ next: (p) => this.applications.set(p.totalElements), error });
    this.appealsApi.list({ status: 'PENDING', size: 1 }).subscribe({ next: (p) => this.appeals.set(p.totalElements), error });

    const pending = this.reportsApi.list({ status: 'PENDING', size: 5 }).pipe(tap((p) => this.pending.set(p.totalElements)));
    forkJoin({
      pending,
      reviews: this.reviewsApi.search({ size: 5, sort: 'createdAt,desc' }),
      resolved: this.reportsApi.list({ status: 'RESOLVED', size: 3 }),
    }).subscribe({
      next: (f) => {
        this.latestReports.set(f.pending.content);
        this.latestReviews.set(f.reviews.content);
        this.resolvedReports.set(f.resolved.content);
        this.feedLoaded.set(true);
      },
      error,
    });
  }

  protected open(r: Report): void {
    this.dialog.open(ReportDecisionDialog, { data: r, panelClass: 'ur-dialog' })
      .afterClosed().subscribe((changed) => { if (changed) this.load(); });
  }
}
