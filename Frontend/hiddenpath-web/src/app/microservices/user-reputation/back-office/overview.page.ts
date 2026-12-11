import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { forkJoin, map } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatTableModule } from '@angular/material/table';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { UsersApi } from '../data-access/users.api';
import { ReportsApi } from '../data-access/reports.api';
import { ReviewsApi } from '../data-access/reviews.api';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { Report, Review, TrustLevel } from '../data-access/models';
import { label, reportStatusTone, TRUST_LEVELS } from '../data-access/levels';
import { CountUp } from '../ui/count-up';

interface KpiCard {
  icon: string;
  label: string;
  value: number;
  color: string;
  link: string;
  queryParams?: Record<string, string>;
}

interface TrustBar {
  level: TrustLevel;
  label: string;
  count: number;
  percent: number;
  color: string;
}

interface FeedItem {
  icon: string;
  text: string;
  sub: string;
  date: string;
  cls: string;
}

const TRUST_COLORS: Record<TrustLevel, string> = {
  NEWCOMER: '#9ca3af',
  BRONZE: '#d97706',
  SILVER: '#6366f1',
  GOLD: '#eab308',
  PLATINUM: '#22c55e',
};

@Component({
  selector: 'app-reputation-overview',
  imports: [DatePipe, RouterLink, MatCardModule, MatIconModule, MatButtonModule, MatTableModule, PageHeader, StatusChip, CountUp],
  template: `
    <div class="page">
      <app-page-header title="Users & reputation" subtitle="Moderation overview" />

      @if (loaded()) {
        <div class="kpi-grid stagger">
          @for (k of kpis(); track k.label) {
            <a class="kpi-card hover-lift" [routerLink]="k.link" [queryParams]="k.queryParams ?? {}">
              <div class="kpi-icon" [style.background]="k.color + '18'" [style.color]="k.color">
                <mat-icon>{{ k.icon }}</mat-icon>
              </div>
              <div class="kpi-body">
                <span class="kpi-value"><app-count-up [target]="k.value" /></span>
                <span class="kpi-label">{{ k.label }}</span>
              </div>
            </a>
          }
        </div>
      } @else {
        <div class="kpi-grid">
          @for (_ of [1,2,3,4,5]; track $index) {
            <div class="skeleton" style="height: 88px"></div>
          }
        </div>
      }

      <div class="row">
        <mat-card class="grow chart-card">
          <h2>Trust level distribution</h2>
          @if (trustDist().length) {
            <div class="chart">
              @for (bar of trustDist(); track bar.level) {
                <div class="chart-row">
                  <span class="chart-label">{{ bar.label }}</span>
                  <div class="chart-track">
                    <div class="chart-fill" [style.width.%]="bar.percent" [style.background]="bar.color"></div>
                  </div>
                  <span class="chart-count">{{ bar.count }}</span>
                </div>
              }
            </div>
          } @else {
            <div class="chart">
              @for (_ of [1,2,3,4,5]; track $index) {
                <div class="skeleton" style="height: 24px; margin-bottom: 8px"></div>
              }
            </div>
          }
        </mat-card>

        <mat-card class="grow feed-card">
          <h2>Recent activity</h2>
          @if (feed().length) {
            <div class="feed stagger">
              @for (item of feed(); track $index) {
                <div class="feed-item">
                  <mat-icon [class]="item.cls">{{ item.icon }}</mat-icon>
                  <div class="feed-text">
                    <span>{{ item.text }}</span>
                    <span class="muted">{{ item.sub }}{{ item.sub ? ' · ' : '' }}{{ item.date | date: 'short' }}</span>
                  </div>
                </div>
              }
            </div>
          } @else {
            <div>
              @for (_ of [1,2,3,4,5]; track $index) {
                <div class="skeleton" style="height: 44px; margin-bottom: 8px"></div>
              }
            </div>
          }
        </mat-card>
      </div>

      <mat-card class="reports-card">
        <h2 class="section-title">Latest pending reports</h2>
        @if (latestReports().length) {
          <div class="table-box">
            <table mat-table [dataSource]="latestReports()" class="full">
              <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'short' }}</td></ng-container>
              <ng-container matColumnDef="target"><th mat-header-cell *matHeaderCellDef>Target</th><td mat-cell *matCellDef="let r">{{ r.targetType }}</td></ng-container>
              <ng-container matColumnDef="reason"><th mat-header-cell *matHeaderCellDef>Reason</th><td mat-cell *matCellDef="let r">{{ r.reason }}</td></ng-container>
              <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Status</th><td mat-cell *matCellDef="let r"><app-status-chip [value]="r.status" [tone]="reportTone(r.status)" /></td></ng-container>
              <tr mat-header-row *matHeaderRowDef="reportCols"></tr>
              <tr mat-row *matRowDef="let row; columns: reportCols"></tr>
            </table>
          </div>
        } @else {
          <p class="muted" style="padding: 0 16px">No pending reports.</p>
        }
        <div class="more"><a mat-button routerLink="../reports">All reports</a></div>
      </mat-card>

      <div class="actions-grid stagger">
        <a class="action-card hover-lift" routerLink="../reports" [queryParams]="{ status: 'PENDING' }">
          <mat-icon>flag</mat-icon>
          <span>Review pending reports</span>
        </a>
        <a class="action-card hover-lift" routerLink="../users" [queryParams]="{ status: 'SUSPENDED' }">
          <mat-icon>person_off</mat-icon>
          <span>Check suspended users</span>
        </a>
        <a class="action-card hover-lift" routerLink="../reviews">
          <mat-icon>rate_review</mat-icon>
          <span>Browse all reviews</span>
        </a>
      </div>
    </div>
  `,
  styles: `
    .kpi-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 16px; }
    .kpi-card { display: flex; align-items: center; gap: 16px; padding: 20px; border-radius: 16px;
      text-decoration: none; color: inherit; background: var(--mat-sys-surface-container-low);
      border: 1px solid var(--mat-sys-outline-variant); }
    .kpi-icon { width: 48px; height: 48px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
    .kpi-body { display: flex; flex-direction: column; }
    .kpi-value { font-size: 28px; font-weight: 700; line-height: 1.2; }
    .kpi-label { font-size: 13px; color: var(--mat-sys-on-surface-variant); }

    .chart-card, .feed-card { padding: 24px; border-radius: 16px; }
    h2 { font-size: 16px; font-weight: 600; margin: 0 0 16px; }
    .section-title { margin: 16px 16px 0; }
    .chart { display: flex; flex-direction: column; gap: 12px; }
    .chart-row { display: flex; align-items: center; gap: 12px; }
    .chart-label { width: 80px; font-size: 13px; font-weight: 500; text-align: right; }
    .chart-track { flex: 1; height: 20px; border-radius: 10px; background: var(--mat-sys-surface-container-high); overflow: hidden; }
    .chart-fill { height: 100%; border-radius: 10px; transition: width 0.8s cubic-bezier(0.4, 0, 0.2, 1); }
    .chart-count { width: 32px; font-size: 14px; font-weight: 600; }

    .feed { display: flex; flex-direction: column; gap: 4px; }
    .feed-item { display: flex; align-items: center; gap: 12px; padding: 8px 10px; border-radius: 10px; }
    .feed-item:hover { background: var(--mat-sys-surface-container); }
    .feed-item mat-icon { font-size: 20px; width: 20px; height: 20px; flex-shrink: 0; }
    .review-icon { color: #b45309; }
    .report-icon { color: var(--mat-sys-error); }
    .resolved-icon { color: #16a34a; }
    .feed-text { display: flex; flex-direction: column; gap: 2px; font-size: 14px; min-width: 0; }
    .feed-text span:first-child { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

    .reports-card { border-radius: 16px; }
    .more { display: flex; justify-content: flex-end; padding: 8px; }

    .actions-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 16px; }
    .action-card { display: flex; align-items: center; gap: 12px; padding: 20px; border-radius: 16px;
      text-decoration: none; color: inherit; background: var(--mat-sys-surface-container-low);
      border: 1px solid var(--mat-sys-outline-variant); cursor: pointer; }
    .action-card mat-icon { color: var(--mat-sys-primary); }
    .action-card span { font-weight: 500; }

    @media (max-width: 600px) { .chart-label { width: 60px; font-size: 12px; } }
  `,
})
export class OverviewPage implements OnInit {
  private readonly users = inject(UsersApi);
  private readonly reportsApi = inject(ReportsApi);
  private readonly reviewsApi = inject(ReviewsApi);
  private readonly applicationsApi = inject(GuideApplicationsApi);
  protected readonly reportTone = reportStatusTone;
  protected readonly reportCols = ['date', 'target', 'reason', 'status'];

  protected readonly loaded = signal(false);
  protected readonly kpis = signal<KpiCard[]>([]);
  protected readonly trustDist = signal<TrustBar[]>([]);
  protected readonly latestReports = signal<Report[]>([]);
  private readonly latestReviews = signal<Review[]>([]);
  private readonly resolvedReports = signal<Report[]>([]);

  protected readonly feed = computed<FeedItem[]>(() => {
    const items: FeedItem[] = [];
    for (const r of this.latestReviews()) {
      items.push({ icon: 'star', text: `${r.authorName} rated ${r.rating}\u2605`, sub: r.comment?.slice(0, 60) ?? '', date: r.createdAt, cls: 'review-icon' });
    }
    for (const r of this.latestReports()) {
      items.push({ icon: 'flag', text: `Report: ${r.reason}`, sub: r.targetType, date: r.createdAt, cls: 'report-icon' });
    }
    for (const r of this.resolvedReports()) {
      items.push({ icon: 'check_circle', text: `Resolved: ${r.reason}`, sub: '', date: r.resolvedAt ?? r.createdAt, cls: 'resolved-icon' });
    }
    return items.sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime()).slice(0, 8);
  });

  ngOnInit(): void {
    const total = map((p: { totalElements: number }) => p.totalElements);

    forkJoin({
      totalUsers: this.users.list({ size: 1 }).pipe(total),
      activeUsers: this.users.list({ status: 'ACTIVE', size: 1 }).pipe(total),
      pending: this.reportsApi.list({ status: 'PENDING', size: 1 }).pipe(total),
      applications: this.applicationsApi.list({ status: 'PENDING', size: 1 }).pipe(total),
      suspended: this.users.list({ status: 'SUSPENDED', size: 1 }).pipe(total),
      banned: this.users.list({ status: 'BANNED', size: 1 }).pipe(total),
    }).subscribe((k) => {
      this.kpis.set([
        { icon: 'group', label: 'Total users', value: k.totalUsers, color: '#3b82f6', link: '../users' },
        { icon: 'verified_user', label: 'Active users', value: k.activeUsers, color: '#22c55e', link: '../users', queryParams: { status: 'ACTIVE' } },
        { icon: 'flag', label: 'Pending reports', value: k.pending, color: '#f59e0b', link: '../reports', queryParams: { status: 'PENDING' } },
        { icon: 'assignment', label: 'Guide applications', value: k.applications, color: '#8b5cf6', link: '../guide-applications' },
        { icon: 'person_off', label: 'Suspended', value: k.suspended, color: '#f97316', link: '../users', queryParams: { status: 'SUSPENDED' } },
        { icon: 'block', label: 'Banned', value: k.banned, color: '#ef4444', link: '../users', queryParams: { status: 'BANNED' } },
      ]);
      this.loaded.set(true);
    });

    // Trust level distribution
    this.users.list({ size: 200 }).subscribe((p) => {
      const counts = new Map<TrustLevel, number>();
      for (const tl of TRUST_LEVELS) counts.set(tl.level, 0);
      for (const u of p.content) counts.set(u.trustLevel, (counts.get(u.trustLevel) ?? 0) + 1);
      const max = Math.max(...counts.values(), 1);
      this.trustDist.set(TRUST_LEVELS.map((tl) => ({
        level: tl.level,
        label: label(tl.level),
        count: counts.get(tl.level) ?? 0,
        percent: ((counts.get(tl.level) ?? 0) / max) * 100,
        color: TRUST_COLORS[tl.level],
      })));
    });

    // Activity feed data
    this.reportsApi.list({ status: 'PENDING', size: 5 }).subscribe((p) => this.latestReports.set(p.content));
    this.reviewsApi.search({ size: 5, sort: 'createdAt,desc' }).subscribe((p) => this.latestReviews.set(p.content));
    this.reportsApi.list({ status: 'RESOLVED', size: 3 }).subscribe((p) => this.resolvedReports.set(p.content));
  }
}
