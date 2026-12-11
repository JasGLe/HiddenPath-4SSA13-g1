import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { PercentPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { PageHeader } from '@shared/ui/page-header';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { TravelerProfile } from '../data-access/models';
import { label, nextTravelerBadge, TRAVELER_BADGES, travelerBadgeRequirements } from '../data-access/levels';
import { RequirementList } from '../ui/requirement-list';
import { TRAVELER_BADGE_COLORS, TravelerBadgeChip } from '../ui/level-badges';
import { StatCard } from '../ui/stat-card';
import { LadderStep, LevelLadder } from '../ui/level-ladder';
import { EmptyIllustration } from '../ui/empty-illustration';

const BADGE_ICONS = { NEW_TRAVELER: 'luggage', EXPLORER: 'explore', GLOBETROTTER: 'public', TRUSTED_TRAVELER: 'verified' } as const;

/** GET /api/users/{me}/traveler-profile (booking-service + experience-service behind it). */
@Component({
  selector: 'app-traveler-dashboard',
  imports: [PercentPipe, RouterLink, MatButtonModule, MatIconModule, PageHeader, RequirementList, TravelerBadgeChip,
    StatCard, LevelLadder, EmptyIllustration],
  template: `
    <div class="ur-page">
      <app-page-header title="My traveler profile" subtitle="Built from your bookings and reviews">
        <a mat-flat-button routerLink="/app/account/traveler/to-review"><mat-icon>rate_review</mat-icon> Experiences to review</a>
      </app-page-header>
      @if (loading()) {
        <div class="ur-skel" style="height: 220px"></div>
        <div class="tiles">@for (_ of [1, 2, 3, 4]; track $index) { <div class="ur-skel" style="height: 130px"></div> }</div>
      } @else if (error()) {
        <div class="ur-card"><app-empty icon="cloud_off" title="Traveler profile unavailable"
          message="The booking service cannot be reached right now. Please try again in a moment.">
          <button mat-stroked-button (click)="ngOnInit()"><mat-icon>refresh</mat-icon> Try again</button></app-empty></div>
      } @else if (p(); as p) {
        <section class="ur-hero hero">
          <div class="medal" [style.--c]="color()"><mat-icon>{{ icon() }}</mat-icon></div>
          <div class="who">
            <span class="ur-kicker">Current badge</span>
            <div class="badge-row"><span class="badge-name">{{ badgeLabel() }}</span><app-traveler-badge [badge]="p.badge" /></div>
            <span class="ur-muted">@if (next(); as n) { Keep exploring to become <b>{{ n }}</b> } @else { You reached the highest badge }</span>
          </div>
          @if (requirements().length) {
            <div class="ur-card req"><span class="ur-kicker">Next badge</span><app-requirement-list [items]="requirements()" /></div>
          }
          <app-level-ladder class="ladder" [steps]="ladder" [current]="currentIndex()" />
        </section>

        <div class="tiles ur-stagger">
          <app-stat-card icon="task_alt" label="Completed bookings" [value]="p.completedBookings" tone="blue" />
          <app-stat-card icon="handshake" label="Reliability" tone="green"
                         [text]="p.reliabilityRate === null ? '–' : (p.reliabilityRate | percent) ?? '–'" />
          <app-stat-card icon="location_city" label="Cities visited" [value]="p.citiesVisited.length" tone="violet" />
          <app-stat-card icon="reviews" label="Review rate" tone="amber"
                         [text]="p.reviewRate === null ? '–' : (p.reviewRate | percent) ?? '–'" />
        </div>

        <section class="ur-card ur-pad">
          <div class="ur-card-head"><h2 class="ur-title">Cities visited</h2><span class="ur-count">{{ p.citiesVisited.length }}</span></div>
          @if (p.citiesVisited.length) {
            <div class="cities ur-stagger">
              @for (c of p.citiesVisited; track c) { <span class="city"><mat-icon>place</mat-icon>{{ c }}</span> }
            </div>
          } @else {
            <app-empty icon="map" title="Your map is still empty" message="Cities appear here after your first completed experience." />
          }
        </section>
      }
    </div>
  `,
  styles: `
    .hero { display: grid; grid-template-columns: auto 1fr minmax(240px, 340px); gap: 24px; align-items: center; }
    .medal { width: 92px; height: 92px; border-radius: 28px; display: grid; place-items: center; color: #fff; position: relative; z-index: 1;
      background: linear-gradient(140deg, color-mix(in srgb, var(--c) 70%, #fff), var(--c));
      box-shadow: 0 14px 30px -12px var(--c); transform: rotate(-6deg); }
    .medal mat-icon { font-size: 46px; width: 46px; height: 46px; transform: rotate(6deg); }
    .who { display: flex; flex-direction: column; gap: 6px; }
    .badge-row { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
    .badge-name { font-size: 30px; font-weight: 700; letter-spacing: -0.02em; color: #101828; }
    .req { padding: 16px 18px; position: relative; z-index: 1; }
    .ladder { grid-column: 1 / -1; margin-top: 8px; position: relative; z-index: 1; }
    .tiles { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: 16px; }
    .cities { display: flex; flex-wrap: wrap; gap: 8px; }
    .city { display: inline-flex; align-items: center; gap: 6px; padding: 8px 14px 8px 10px; border-radius: 999px; font-weight: 500;
      background: #f5f3ff; color: #5b3cc4; border: 1px solid #e6defd; }
    .city mat-icon { font-size: 18px; width: 18px; height: 18px; }
    @media (max-width: 900px) { .hero { grid-template-columns: auto 1fr; } .req { grid-column: 1 / -1; } }
  `,
})
export class TravelerDashboardPage implements OnInit {
  private readonly api = inject(UsersApi);
  private readonly store = inject(CurrentUserStore);
  protected readonly p = signal<TravelerProfile | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly badgeLabel = computed(() => label(this.p()?.badge ?? 'NEW_TRAVELER'));
  protected readonly color = computed(() => TRAVELER_BADGE_COLORS[this.p()?.badge ?? 'NEW_TRAVELER']);
  protected readonly icon = computed(() => BADGE_ICONS[this.p()?.badge ?? 'NEW_TRAVELER']);
  protected readonly currentIndex = computed(() => TRAVELER_BADGES.findIndex((b) => b.badge === (this.p()?.badge ?? 'NEW_TRAVELER')));
  protected readonly next = computed(() => { const n = this.p() && nextTravelerBadge(this.p()!.badge); return n ? label(n.badge) : null; });
  protected readonly requirements = computed(() => (this.p() ? travelerBadgeRequirements(this.p()!) : []));
  protected readonly ladder: LadderStep[] = TRAVELER_BADGES.map((b) => ({
    label: label(b.badge), icon: BADGE_ICONS[b.badge], color: TRAVELER_BADGE_COLORS[b.badge],
    hint: b.minCompleted ? `${b.minCompleted} trip${b.minCompleted > 1 ? 's' : ''}` : 'start',
  }));

  ngOnInit(): void {
    this.loading.set(true);
    this.error.set(false);
    this.api.travelerProfile(this.store.id()!).subscribe({
      next: (p) => { this.p.set(p); this.loading.set(false); },
      error: () => { this.error.set(true); this.loading.set(false); },
    });
  }
}
