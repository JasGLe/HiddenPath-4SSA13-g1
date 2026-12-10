import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatTableModule } from '@angular/material/table';
import { MatDialog } from '@angular/material/dialog';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { ToastService } from '@shared/ui/toast.service';
import { UsersApi } from '../data-access/users.api';
import { ReportsApi } from '../data-access/reports.api';
import { ReviewsApi } from '../data-access/reviews.api';
import { Report, Reputation, Review, User, UserStatus } from '../data-access/models';
import { reportStatusTone, userStatusTone } from '../data-access/levels';
import { TrustLevelBadge } from '../ui/level-badges';
import { StarRating } from '../ui/star-rating';
import { ReportDecisionDialog } from './report-decision-dialog';

/** Profile, status actions, reports against the user, reviews written by the user. */
@Component({
  selector: 'app-user-detail-admin',
  imports: [DatePipe, RouterLink, MatCardModule, MatButtonModule, MatTableModule, PageHeader, StatusChip, TrustLevelBadge, StarRating],
  template: `
    <div class="page">
      <a mat-button routerLink="/admin/reputation/users" class="back">\u2190 Users</a>
      @if (user(); as u) {
        <app-page-header [title]="u.firstName + ' ' + u.lastName" [subtitle]="u.email + ' · joined ' + (u.createdAt | date: 'mediumDate')">
          <button mat-stroked-button (click)="setStatus('ACTIVE')" [disabled]="u.status === 'ACTIVE'">Activate</button>
          <button mat-stroked-button (click)="setStatus('SUSPENDED')" [disabled]="u.status === 'SUSPENDED'">Suspend</button>
          <button mat-flat-button class="ban" (click)="setStatus('BANNED')" [disabled]="u.status === 'BANNED'">Ban</button>
        </app-page-header>
        <mat-card class="card">
          <div class="profile-row">
            @if (u.avatarUrl) {
              <div class="avatar-ring"><img [src]="u.avatarUrl" alt="" class="avatar"></div>
            }
            <div class="profile-info">
              <div class="chips"><app-status-chip [value]="u.status" [tone]="statusTone(u.status)" /><app-trust-level-badge [level]="u.trustLevel" /></div>
              <div class="muted">{{ u.phone || 'no phone' }} · {{ u.country || 'no country' }}
                @if (rep(); as r) { · {{ r.totalReviews }} review(s) received, average {{ r.averageRating }} }</div>
              @if (u.bio) { <p>{{ u.bio }}</p> }
            </div>
          </div>
        </mat-card>

        <mat-card class="table-box section-card">
          <h2 class="title">Reports against this user ({{ reports().length }})</h2>
          <table mat-table [dataSource]="reports()" class="full">
            <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'mediumDate' }}</td></ng-container>
            <ng-container matColumnDef="reason"><th mat-header-cell *matHeaderCellDef>Reason</th><td mat-cell *matCellDef="let r">{{ r.reason }}</td></ng-container>
            <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Status</th><td mat-cell *matCellDef="let r"><app-status-chip [value]="r.status" [tone]="reportTone(r.status)" /></td></ng-container>
            <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th><td mat-cell *matCellDef="let r"><button mat-button (click)="openReport(r)">Open</button></td></ng-container>
            <tr mat-header-row *matHeaderRowDef="reportCols"></tr>
            <tr mat-row *matRowDef="let row; columns: reportCols"></tr>
          </table>
        </mat-card>

        <mat-card class="table-box section-card">
          <h2 class="title">Reviews written ({{ reviews().length }})</h2>
          <table mat-table [dataSource]="reviews()" class="full">
            <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'mediumDate' }}</td></ng-container>
            <ng-container matColumnDef="rating"><th mat-header-cell *matHeaderCellDef>Rating</th><td mat-cell *matCellDef="let r"><app-star-rating [value]="r.rating" /></td></ng-container>
            <ng-container matColumnDef="comment"><th mat-header-cell *matHeaderCellDef>Comment</th><td mat-cell *matCellDef="let r">{{ r.comment || '–' }}</td></ng-container>
            <tr mat-header-row *matHeaderRowDef="reviewCols"></tr>
            <tr mat-row *matRowDef="let row; columns: reviewCols"></tr>
          </table>
        </mat-card>
      }
    </div>
  `,
  styles: `
    .back { align-self: flex-start; }
    .card { padding: 24px; display: flex; flex-direction: column; gap: 8px; border-radius: 16px; }
    .profile-row { display: flex; gap: 20px; align-items: center; flex-wrap: wrap; }
    .avatar-ring { padding: 3px; border-radius: 50%; background: linear-gradient(135deg, var(--mat-sys-primary), var(--mat-sys-tertiary)); flex-shrink: 0; }
    .avatar { width: 64px; height: 64px; border-radius: 50%; object-fit: cover; display: block; border: 2px solid var(--mat-sys-surface); }
    .profile-info { display: flex; flex-direction: column; gap: 4px; }
    .chips { display: flex; gap: 8px; }
    .section-card { border-radius: 16px; }
    .title { font-size: 16px; margin: 16px; }
    .ban { --mat-button-filled-container-color: var(--mat-sys-error); --mat-button-filled-label-text-color: var(--mat-sys-on-error); }
    p { margin: 4px 0 0; }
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
  protected readonly reportCols = ['date', 'reason', 'status', 'actions'];
  protected readonly reviewCols = ['date', 'rating', 'comment'];
  protected readonly user = signal<User | null>(null);
  protected readonly rep = signal<Reputation | null>(null);
  protected readonly reports = signal<Report[]>([]);
  protected readonly reviews = signal<Review[]>([]);

  constructor() {
    effect(() => { this.id(); untracked(() => this.load()); });
  }

  load(): void {
    const id = this.id();
    this.users.getById(id).subscribe((u) => this.user.set(u));
    this.users.reputation(id).subscribe((r) => this.rep.set(r));
    this.reportsApi.list({ targetType: 'USER', targetId: id, size: 50 }).subscribe((p) => this.reports.set(p.content));
    this.reviewsApi.search({ authorId: id, size: 50 }).subscribe((p) => this.reviews.set(p.content));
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
    this.dialog.open(ReportDecisionDialog, { data: r }).afterClosed().subscribe((changed) => { if (changed) this.load(); });
  }
}
