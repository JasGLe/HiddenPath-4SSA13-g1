import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatTableModule } from '@angular/material/table';
import { MatDialog } from '@angular/material/dialog';
import { StatusChip } from '@shared/ui/status-chip';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { ToastService } from '@shared/ui/toast.service';
import { UsersApi } from '../data-access/users.api';
import { ReportsApi } from '../data-access/reports.api';
import { ReviewsApi } from '../data-access/reviews.api';
import { GuideBadge, Report, Reputation, ReputationPoint, Review, User, UserStatus } from '../data-access/models';
import { label, reportStatusTone, userStatusTone } from '../data-access/levels';
import { Avatar } from '../ui/avatar';
import { ReputationHistory } from '../ui/reputation-history';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';
import { GuideBadgeChip, TrustLevelBadge } from '../ui/level-badges';
import { StarRating } from '../ui/star-rating';
import { ReportDecisionDialog } from './report-decision-dialog';

/** Profile, status actions, reports against the user, reviews written by the user. */
@Component({
  selector: 'app-user-detail-admin',
  imports: [DatePipe, DecimalPipe, RouterLink, MatIconModule, MatButtonModule, MatTableModule, StatusChip, TrustLevelBadge, GuideBadgeChip, StarRating, Avatar, EmptyIllustration, ReputationHistory, Unavailable],
  template: `
    <div class="ur-page">
      <a mat-button routerLink="/admin/reputation/users" class="back"><mat-icon>arrow_back</mat-icon> All users</a>
      @if (user(); as u) {
        <section class="ur-card profile">
          <div class="cover"></div>
          <div class="body">
            <app-avatar [name]="u.firstName + ' ' + u.lastName" [src]="u.avatarUrl" [size]="88" [ring]="true" class="av" />
            <div class="id">
              <h1>{{ u.firstName }} {{ u.lastName }}</h1>
              <div class="chips">
                <app-status-chip [value]="u.status" [label]="pretty(u.status)" [tone]="statusTone(u.status)" />
                <app-trust-level-badge [level]="u.trustLevel" />
                @for (b of badges(); track b) { <app-guide-badge [badge]="b" /> }
              </div>
            </div>
            <div class="acts">
              <button mat-stroked-button (click)="setStatus('ACTIVE')" [disabled]="u.status === 'ACTIVE'"><mat-icon>check_circle</mat-icon> Activate</button>
              <button mat-stroked-button (click)="setStatus('SUSPENDED')" [disabled]="u.status === 'SUSPENDED'"><mat-icon>pause_circle</mat-icon> Suspend</button>
              <button mat-flat-button class="ur-danger-flat" (click)="setStatus('BANNED')" [disabled]="u.status === 'BANNED'"><mat-icon>block</mat-icon> Ban</button>
            </div>
          </div>
          <div class="facts">
            <div><mat-icon>mail</mat-icon><span>{{ u.email }}</span></div>
            <div><mat-icon>call</mat-icon><span>{{ u.phone || 'No phone' }}</span></div>
            <div><mat-icon>place</mat-icon><span>{{ u.country || 'No country' }}</span></div>
            <div><mat-icon>event</mat-icon><span>Joined {{ u.createdAt | date: 'd MMM y' }}</span></div>
            @if (rep(); as r) { <div><mat-icon>star</mat-icon><span>{{ r.averageRating | number: '1.1-1' }} avg · {{ r.totalReviews }} received</span></div> }
          </div>
          @if (u.bio) { <p class="bio">{{ u.bio }}</p> }
        </section>

        @if (history().length) {
          <section class="ur-card ur-pad"><div class="ur-card-head"><h2 class="ur-title">Reputation history</h2></div>
            <app-reputation-history [points]="history()" /></section>
        }

        <div class="ur-grid-12">
          <section class="ur-card ur-table-card ur-span-7">
            <div class="ur-card-head ur-pad h"><h2 class="ur-title">Reports against this user</h2>@if (reports(); as r) { <span class="ur-count">{{ r.length }}</span> }</div>
            @if (reportsError()) {
              <app-unavailable title="Reports unavailable" service="reputation" [error]="reportsError()" (retry)="loadReports()" />
            } @else if (reports() === null) {
              <div class="wait"><div class="ur-skel" style="height: 120px"></div></div>
            } @else if (reports()!.length) {
              <div class="ur-scroll">
                <table mat-table [dataSource]="reports()!" class="ur-table">
                  <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r" class="ur-muted">{{ r.createdAt | date: 'd MMM y' }}</td></ng-container>
                  <ng-container matColumnDef="reason"><th mat-header-cell *matHeaderCellDef>Reason</th><td mat-cell *matCellDef="let r">{{ r.reason }}</td></ng-container>
                  <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Status</th><td mat-cell *matCellDef="let r"><app-status-chip [value]="r.status" [label]="pretty(r.status)" [tone]="reportTone(r.status)" /></td></ng-container>
                  <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th><td mat-cell *matCellDef="let r"><button mat-button (click)="openReport(r)">Open</button></td></ng-container>
                  <tr mat-header-row *matHeaderRowDef="reportCols"></tr>
                  <tr mat-row *matRowDef="let row; columns: reportCols"></tr>
                </table>
              </div>
            } @else { <app-empty icon="shield" title="Clean record" message="Nobody has reported this user." /> }
          </section>

          <section class="ur-card ur-pad ur-span-5">
            <div class="ur-card-head"><h2 class="ur-title">Reviews written</h2>@if (reviews(); as r) { <span class="ur-count">{{ r.length }}</span> }</div>
            @if (reviewsError()) {
              <app-unavailable title="Reviews unavailable" service="reputation" [error]="reviewsError()" (retry)="loadReviews()" />
            } @else if (reviews() === null) {
              <div class="ur-skel" style="height: 120px"></div>
            } @else if (reviews()!.length) {
              <ul class="reviews">
                @for (r of reviews()!; track r.id) {
                  <li><div class="rv-top"><app-star-rating [value]="r.rating" /><span class="ur-muted">{{ r.createdAt | date: 'd MMM y' }}</span></div>
                    @if (r.hidden) { <app-status-chip value="HIDDEN" label="Hidden" /> }
                    <p>{{ r.comment || 'No comment' }}</p></li>
                }
              </ul>
            } @else { <app-empty icon="rate_review" title="No reviews yet" /> }
          </section>
        </div>
      } @else if (error()) {
        <div class="ur-card"><app-unavailable title="User unavailable" service="reputation" [error]="error()" (retry)="load()" /></div>
      } @else {
        <div class="ur-skel" style="height: 260px"></div>
      }
    </div>
  `,
  styles: `
    .back { align-self: flex-start; }
    .profile { overflow: hidden; }
    .cover { height: 96px; background: var(--ur-cover); }
    .body { display: flex; align-items: flex-start; gap: 18px; flex-wrap: wrap; padding: 0 24px; margin-top: -44px; }
    .id { flex: 1 1 220px; margin-top: 56px; }
    h1 { margin: 0 0 6px; font-size: 24px; font-weight: 700; letter-spacing: -0.02em; }
    .chips { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
    .acts { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 60px; }
    .facts { display: flex; flex-wrap: wrap; gap: 10px 22px; padding: 18px 24px 20px; color: #475467; font-size: 14px; }
    .facts div { display: inline-flex; align-items: center; gap: 6px; }
    .facts mat-icon { font-size: 18px; width: 18px; height: 18px; color: #98a2b3; }
    .bio { margin: 0; padding: 0 24px 22px; color: #344054; line-height: 1.55; }
    .wait { padding: 0 24px 22px; }
    .h { margin: 0; padding-bottom: 12px; }
    .reviews { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
    .reviews li { padding: 12px 14px; border-radius: 14px; background: #f8f9fb; }
    .rv-top { display: flex; justify-content: space-between; align-items: center; }
    .reviews p { margin: 6px 0 0; color: #344054; font-size: 14px; }
  `,
})
export class UserDetailPage {
  readonly id = input.required<string>();
  private readonly users = inject(UsersApi);
  private readonly reportsApi = inject(ReportsApi);
  private readonly reviewsApi = inject(ReviewsApi);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  private readonly dialog = inject(MatDialog);
  protected readonly statusTone = userStatusTone;
  protected readonly reportTone = reportStatusTone;
  protected readonly pretty = label;
  protected readonly reportCols = ['date', 'reason', 'status', 'actions'];
  protected readonly reviewCols = ['date', 'rating', 'comment'];
  protected readonly user = signal<User | null>(null);
  protected readonly rep = signal<Reputation | null>(null);
  protected readonly badges = signal<GuideBadge[]>([]);
  protected readonly history = signal<ReputationPoint[]>([]);
  protected readonly reports = signal<Report[] | null>(null);
  protected readonly reviews = signal<Review[] | null>(null);
  protected readonly error = signal<unknown>(null);
  protected readonly reportsError = signal<unknown>(null);
  protected readonly reviewsError = signal<unknown>(null);

  constructor() {
    effect(() => { this.id(); untracked(() => this.load()); });
  }

  load(): void {
    const id = this.id();
    this.error.set(null);
    this.users.getById(id).subscribe({ next: (u) => this.user.set(u), error: (e) => this.error.set(e) });
    this.users.reputation(id).subscribe({ next: (r) => this.rep.set(r), error: () => undefined });
    this.history.set([]);
    this.users.reputationHistory(id).subscribe({ next: (h) => this.history.set(h), error: () => undefined });
    this.badges.set([]);
    this.users.guideBadges(id).subscribe({ next: (b) => this.badges.set(b.badges), error: () => undefined });
    this.loadReports();
    this.loadReviews();
  }

  loadReports(): void {
    this.reportsError.set(null);
    this.reportsApi.list({ targetType: 'USER', targetId: this.id(), size: 50 })
      .subscribe({ next: (p) => this.reports.set(p.content), error: (e) => this.reportsError.set(e) });
  }

  loadReviews(): void {
    this.reviewsError.set(null);
    this.reviewsApi.search({ authorId: this.id(), includeHidden: true, size: 50 })
      .subscribe({ next: (p) => this.reviews.set(p.content), error: (e) => this.reviewsError.set(e) });
  }

  async setStatus(status: UserStatus): Promise<void> {
    const u = this.user();
    if (!u) return;
    const ok = await this.confirm.ask({
      title: `${status === 'ACTIVE' ? 'Activate' : status === 'SUSPENDED' ? 'Suspend' : 'Ban'} ${u.firstName} ${u.lastName}?`,
      message: 'The user is notified of the change.',
      confirmLabel: status === 'ACTIVE' ? 'Activate' : status === 'SUSPENDED' ? 'Suspend' : 'Ban',
      danger: status !== 'ACTIVE',
    });
    if (!ok) return;
    this.users.setStatus(u.id, status).subscribe((updated) => { this.user.set(updated); this.toast.success(`Status set to ${status}`); });
  }

  openReport(r: Report): void {
    this.dialog.open(ReportDecisionDialog, { data: r, panelClass: 'ur-dialog' }).afterClosed().subscribe((changed) => { if (changed) this.load(); });
  }
}
