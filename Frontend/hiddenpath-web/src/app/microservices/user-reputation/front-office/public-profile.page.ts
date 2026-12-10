import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { PercentPipe } from '@angular/common';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { PageHeader } from '@shared/ui/page-header';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { Reputation, TravelerProfile, User } from '../data-access/models';
import { TravelerBadgeChip, TrustLevelBadge } from '../ui/level-badges';
import { RatingDistribution } from '../ui/rating-distribution';
import { GuideReviewsTable } from '../ui/guide-reviews-table';
import { ReportDialog } from '../ui/report-dialog';

/** /app/account/users/:id — guide reputation (if reviewed) and traveler badge (if available). */
@Component({
  selector: 'app-public-profile',
  imports: [PercentPipe, MatCardModule, MatButtonModule, PageHeader, TrustLevelBadge, TravelerBadgeChip, RatingDistribution, GuideReviewsTable],
  template: `
    @if (user(); as u) {
      <div class="page">
        <app-page-header [title]="u.firstName + ' ' + u.lastName" [subtitle]="u.country ?? ''">
          @if (u.id !== store.id()) { <button mat-stroked-button (click)="report(u)">Report user</button> }
        </app-page-header>
        <mat-card class="card">
          <div class="profile-header">
            @if (u.avatarUrl) {
              <div class="avatar-ring"><img [src]="u.avatarUrl" alt="" class="avatar"></div>
            } @else {
              <div class="avatar-ring"><div class="avatar initials">{{ u.firstName.charAt(0) }}{{ u.lastName.charAt(0) }}</div></div>
            }
            <div class="profile-info">
              <div class="chips">
                @if (rep()?.totalReviews) { <app-trust-level-badge [level]="u.trustLevel" /> }
                @if (traveler(); as t) { <app-traveler-badge [badge]="t.badge" /> }
              </div>
              @if (u.bio) { <p>{{ u.bio }}</p> }
              @if (traveler(); as t) {
                <p class="muted">{{ t.completedBookings }} trips · {{ t.citiesVisited.length }} cities ·
                  reliability {{ t.reliabilityRate === null ? '–' : (t.reliabilityRate | percent) }}</p>
              }
            </div>
          </div>
        </mat-card>
        @if (rep(); as r) {
          @if (r.totalReviews > 0) {
            <div class="row">
              <mat-card class="card side"><app-rating-distribution [rep]="r" /></mat-card>
              <mat-card class="grow"><app-guide-reviews-table [guideId]="u.id" /></mat-card>
            </div>
          }
        }
      </div>
    }
  `,
  styles: `
    .card { padding: 24px; border-radius: 16px; }
    .profile-header { display: flex; gap: 20px; align-items: center; flex-wrap: wrap; }
    .avatar-ring { padding: 3px; border-radius: 50%; background: linear-gradient(135deg, var(--mat-sys-primary), var(--mat-sys-tertiary)); flex-shrink: 0; }
    .avatar { width: 80px; height: 80px; border-radius: 50%; object-fit: cover; display: block; border: 3px solid var(--mat-sys-surface); }
    .initials { width: 80px; height: 80px; border-radius: 50%; display: flex; align-items: center; justify-content: center; font-size: 28px; font-weight: 500;
      background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container); border: 3px solid var(--mat-sys-surface); }
    .profile-info { display: flex; flex-direction: column; gap: 4px; }
    .side { flex: 1 1 280px; max-width: 360px; }
    .chips { display: flex; gap: 8px; }
    p { margin: 4px 0 0; }
  `,
})
export class PublicProfilePage {
  /** Route param :id (withComponentInputBinding). */
  readonly id = input.required<string>();
  protected readonly store = inject(CurrentUserStore);
  private readonly api = inject(UsersApi);
  private readonly dialog = inject(MatDialog);
  protected readonly user = signal<User | null>(null);
  protected readonly rep = signal<Reputation | null>(null);
  protected readonly traveler = signal<TravelerProfile | null>(null);

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => {
        this.user.set(null); this.rep.set(null); this.traveler.set(null);
        this.api.getById(id).subscribe((u) => this.user.set(u));
        this.api.reputation(id).subscribe((r) => this.rep.set(r));
        this.api.travelerProfile(id).subscribe({ next: (t) => this.traveler.set(t.completedBookings > 0 ? t : null), error: () => undefined });
      });
    });
  }

  report(u: User): void {
    this.dialog.open(ReportDialog, { data: { targetType: 'USER', targetId: u.id, subject: `${u.firstName} ${u.lastName}` } });
  }
}
