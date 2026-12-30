import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { PercentPipe } from '@angular/common';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { isOutage } from '@core/http/outage';
import { Unavailable } from '@shared/ui/unavailable';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { GuideBadge, Reputation, TravelerProfile, User } from '../data-access/models';
import { GuideBadgeChip, TravelerBadgeChip, TrustLevelBadge } from '../ui/level-badges';
import { RatingDistribution } from '../ui/rating-distribution';
import { GuideReviewsTable } from '../ui/guide-reviews-table';
import { ReportDialog } from '../ui/report-dialog';
import { Avatar } from '../ui/avatar';

/** /app/account/users/:id — guide reputation (if reviewed) and traveler badge (if available). */
@Component({
  selector: 'app-public-profile',
  imports: [PercentPipe, MatIconModule, MatButtonModule, TrustLevelBadge, GuideBadgeChip, TravelerBadgeChip, RatingDistribution, GuideReviewsTable, Avatar, Unavailable],
  template: `
    @if (user(); as u) {
      <div class="ur-page">
        <section class="ur-card hero">
          <div class="cover"></div>
          <div class="body">
            <app-avatar [name]="u.firstName + ' ' + u.lastName" [src]="u.avatarUrl" [size]="96" [ring]="true" />
            <div class="id">
              <h1>{{ u.firstName }} {{ u.lastName }}</h1>
              <div class="chips">
                @if (rep()?.totalReviews) { <app-trust-level-badge [level]="u.trustLevel" /> }
                @for (b of badges(); track b) { <app-guide-badge [badge]="b" /> }
                @if (traveler(); as t) { <app-traveler-badge [badge]="t.badge" /> }
                @if (u.country) { <span class="ur-muted place"><mat-icon>place</mat-icon>{{ u.country }}</span> }
              </div>
            </div>
            @if (u.id !== store.id()) { <button mat-stroked-button class="rep" (click)="report(u)"><mat-icon>outlined_flag</mat-icon> Report user</button> }
          </div>
          @if (u.bio) { <p class="bio">{{ u.bio }}</p> }
          @if (traveler(); as t) {
            <div class="facts">
              <div><b>{{ t.completedBookings }}</b><span>trips</span></div>
              <div><b>{{ t.citiesVisited.length }}</b><span>cities</span></div>
              <div><b>{{ t.reliabilityRate === null ? '–' : (t.reliabilityRate | percent) }}</b><span>reliability</span></div>
            </div>
          } @else if (travelerOutage()) {
            <p class="bio off"><mat-icon>cloud_off</mat-icon> Trips and cities are unavailable: the booking service cannot be reached right now.</p>
          }
        </section>
        @if (rep(); as r) {
          @if (r.totalReviews > 0) {
            <div class="ur-grid-12">
              <section class="ur-card ur-pad ur-span-4 ratings"><div class="ur-card-head"><h2 class="ur-title">Ratings</h2></div><app-rating-distribution [rep]="r" /></section>
              <section class="ur-card ur-pad ur-span-8"><div class="ur-card-head"><h2 class="ur-title">What travelers say</h2></div>
                <app-guide-reviews-table [guideId]="u.id" /></section>
            </div>
          }
        } @else if (repError()) { <div class="ur-card"><app-unavailable title="Ratings unavailable" service="reputation" [error]="repError()" (retry)="loadReputation()" /></div> }
      </div>
    } @else if (error()) {
      <div class="ur-page"><div class="ur-card"><app-unavailable title="Profile unavailable" service="reputation" [error]="error()" (retry)="load()" /></div></div>
    } @else {
      <div class="ur-page"><div class="ur-skel" style="height: 240px"></div></div>
    }
  `,
  styles: `
    .hero { overflow: hidden; }
    .cover { height: 110px; background: var(--ur-cover); }
    .body { display: flex; align-items: flex-start; flex-wrap: wrap; gap: 18px; padding: 0 24px 18px; margin-top: -48px; }
    .id { flex: 1 1 240px; margin-top: 60px; }
    h1 { margin: 0 0 6px; font-size: 26px; font-weight: 700; letter-spacing: -0.02em; color: #101828; }
    .chips { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
    .rep { margin-top: 64px; }
    .place { display: inline-flex; align-items: center; gap: 4px; }
    .place mat-icon { font-size: 16px; width: 16px; height: 16px; }
    .bio { margin: 0; padding: 0 24px 20px; color: #344054; line-height: 1.6; max-width: 760px; }
    .off { display: flex; align-items: center; gap: 8px; color: #667085; font-size: 14px; }
    .off mat-icon { font-size: 18px; width: 18px; height: 18px; flex-shrink: 0; }
    .ratings { align-self: start; }
    .facts { display: flex; gap: 0; border-top: 1px solid #eef0f4; }
    .facts div { flex: 1; display: flex; flex-direction: column; align-items: center; padding: 14px; }
    .facts div + div { border-left: 1px solid #eef0f4; }
    .facts b { font-size: 20px; color: #101828; } .facts span { font-size: 12px; color: #667085; }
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
  protected readonly badges = signal<GuideBadge[]>([]);
  protected readonly error = signal<unknown>(null);
  protected readonly repError = signal<unknown>(null);
  protected readonly travelerOutage = signal(false);
  protected readonly traveler = signal<TravelerProfile | null>(null);

  constructor() {
    effect(() => { this.id(); untracked(() => this.load()); });
  }

  load(): void {
    const id = this.id();
    this.user.set(null); this.rep.set(null); this.traveler.set(null); this.badges.set([]);
    this.error.set(null); this.travelerOutage.set(false);
    this.api.getById(id).subscribe({ next: (u) => this.user.set(u), error: (e) => this.error.set(e) });
    this.loadReputation();
    this.api.guideBadges(id).subscribe({ next: (b) => this.badges.set(b.badges), error: () => undefined });
    this.api.travelerProfile(id).subscribe({
      next: (t) => this.traveler.set(t.completedBookings > 0 ? t : null),
      error: (e) => this.travelerOutage.set(isOutage(e)), // 403: this visitor may not see the trips
    });
  }

  loadReputation(): void {
    this.repError.set(null);
    this.api.reputation(this.id()).subscribe({ next: (r) => this.rep.set(r), error: (e) => this.repError.set(e) });
  }

  report(u: User): void {
    this.dialog.open(ReportDialog, { data: { targetType: 'USER', targetId: u.id, subject: `${u.firstName} ${u.lastName}` }, panelClass: 'ur-dialog' });
  }
}
