import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { PercentPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatIconModule } from '@angular/material/icon';
import { PageHeader } from '@shared/ui/page-header';
import { EmptyState } from '@shared/ui/empty-state';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { TravelerProfile } from '../data-access/models';
import { label, nextTravelerBadge, travelerBadgeRequirements } from '../data-access/levels';
import { RequirementList } from '../ui/requirement-list';
import { TravelerBadgeChip } from '../ui/level-badges';

/** GET /api/users/{me}/traveler-profile (booking-service + experience-service behind it). */
@Component({
  selector: 'app-traveler-dashboard',
  imports: [PercentPipe, RouterLink, MatCardModule, MatButtonModule, MatChipsModule, MatIconModule,
    PageHeader, EmptyState, RequirementList, TravelerBadgeChip],
  template: `
    <div class="page">
      <app-page-header title="My traveler profile" subtitle="Built from your bookings and reviews">
        <a mat-stroked-button routerLink="/app/account/traveler/to-review">Experiences to review</a>
      </app-page-header>
      @if (loading()) {
        <div class="tiles">
          @for (_ of [1,2,3,4]; track $index) { <div class="skeleton" style="height: 100px"></div> }
        </div>
      } @else if (error()) {
        <app-empty-state icon="cloud_off" message="Your traveler profile is not available right now (booking-service unreachable). Try again later." />
      } @else if (p(); as p) {
        <mat-card class="hero">
          <div class="medal"><mat-icon>public</mat-icon></div>
          <div class="grow">
            <div class="muted">Current badge</div>
            <div class="badge-row">
              <span class="badge-name">{{ badgeLabel() }}</span>
              <app-traveler-badge [badge]="p.badge" />
            </div>
            @if (next(); as n) { <div class="muted">Next: {{ n }}</div> } @else { <div class="muted">Highest badge reached</div> }
          </div>
          <app-requirement-list class="grow" [items]="requirements()" />
        </mat-card>
        <div class="tiles stagger">
          <mat-card class="tile hover-lift"><div class="muted">Completed bookings</div><div class="num">{{ p.completedBookings }}</div></mat-card>
          <mat-card class="tile hover-lift"><div class="muted">Reliability</div><div class="num">{{ p.reliabilityRate === null ? '–' : (p.reliabilityRate | percent) }}</div></mat-card>
          <mat-card class="tile hover-lift"><div class="muted">Cities visited</div><div class="num">{{ p.citiesVisited.length }}</div></mat-card>
          <mat-card class="tile hover-lift"><div class="muted">Review rate</div><div class="num">{{ p.reviewRate === null ? '–' : (p.reviewRate | percent) }}</div></mat-card>
        </div>
        <mat-card class="cities">
          <h2>Cities visited</h2>
          @if (p.citiesVisited.length) {
            <mat-chip-set aria-label="Cities visited">@for (c of p.citiesVisited; track c) { <mat-chip>{{ c }}</mat-chip> }</mat-chip-set>
          } @else { <p class="muted">No completed trip yet.</p> }
        </mat-card>
      }
    </div>
  `,
  styles: `
    .hero { padding: 24px; display: flex; flex-direction: row; flex-wrap: wrap; gap: 24px; align-items: center; border-radius: 16px; }
    .medal { width: 88px; height: 88px; border-radius: 50%; border: 6px solid var(--mat-sys-primary); display: flex; align-items: center; justify-content: center; }
    .medal mat-icon { font-size: 40px; width: 40px; height: 40px; color: var(--mat-sys-primary); }
    .badge-row { display: flex; align-items: center; gap: 10px; }
    .badge-name { font-size: 26px; font-weight: 700; }
    .tiles { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 16px; }
    .tile { padding: 20px; border-radius: 16px; } .num { font-size: 28px; font-weight: 700; }
    .cities { padding: 20px; border-radius: 16px; } .cities h2 { margin: 0 0 8px; font-size: 16px; }
  `,
})
export class TravelerDashboardPage implements OnInit {
  private readonly api = inject(UsersApi);
  private readonly store = inject(CurrentUserStore);
  protected readonly p = signal<TravelerProfile | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly badgeLabel = computed(() => label(this.p()?.badge ?? 'NEW_TRAVELER'));
  protected readonly next = computed(() => { const n = this.p() && nextTravelerBadge(this.p()!.badge); return n ? label(n.badge) : null; });
  protected readonly requirements = computed(() => (this.p() ? travelerBadgeRequirements(this.p()!) : []));

  ngOnInit(): void {
    this.api.travelerProfile(this.store.id()!).subscribe({
      next: (p) => { this.p.set(p); this.loading.set(false); },
      error: () => { this.error.set(true); this.loading.set(false); },
    });
  }
}
