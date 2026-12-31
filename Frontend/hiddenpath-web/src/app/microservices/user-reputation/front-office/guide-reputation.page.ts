import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { PageHeader } from '@shared/ui/page-header';
import { Unavailable } from '@shared/ui/unavailable';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { GuideBadges, Reputation, ReputationPoint } from '../data-access/models';
import { GUIDE_BADGES, guideBadgeRequirements, label, nextTrustLevel, TRUST_LEVELS, trustLevelRequirements } from '../data-access/levels';
import { TRUST_LEVEL_COLORS, TrustLevelBadge } from '../ui/level-badges';
import { RatingDistribution } from '../ui/rating-distribution';
import { ReputationHistory } from '../ui/reputation-history';
import { RequirementList } from '../ui/requirement-list';
import { StatCard } from '../ui/stat-card';
import { LadderStep, LevelLadder } from '../ui/level-ladder';

const LEVEL_ICONS = { NEWCOMER: 'eco', BRONZE: 'military_tech', SILVER: 'workspace_premium', GOLD: 'emoji_events', PLATINUM: 'diamond' } as const;

/** GET /api/users/{me}/reputation */
@Component({
  selector: 'app-guide-reputation',
  imports: [DecimalPipe, RouterLink, MatButtonModule, MatIconModule, PageHeader, TrustLevelBadge, RatingDistribution, ReputationHistory, RequirementList,
    StatCard, LevelLadder, Unavailable],
  template: `
    <div class="ur-page">
      <app-page-header title="My reputation" subtitle="Your trust level is recomputed after each new review">
        <a mat-stroked-button routerLink="/app/account/guide/reviews"><mat-icon>forum</mat-icon> Reviews about me</a>
      </app-page-header>
      @if (rep(); as rep) {
        <section class="ur-hero hero">
          <div class="medal" [style.--c]="color()"><mat-icon>{{ icon() }}</mat-icon></div>
          <div class="who">
            <span class="ur-kicker">Trust level</span>
            <div class="row"><span class="lvl">{{ levelLabel() }}</span><app-trust-level-badge [level]="store.user()!.trustLevel" /></div>
            <span class="ur-muted">
              @if (nextLabel(); as n) { Next: <b>{{ n }}</b> · also needs {{ nextExperiences() }} reviewed experience(s) still published }
              @else { Highest level reached. Travelers trust you! }
            </span>
          </div>
          <app-level-ladder class="ladder" [steps]="ladder" [current]="currentIndex()" />
        </section>

        <div class="tiles ur-stagger">
          <app-stat-card icon="star" label="Average rating" tone="amber" [text]="(rep.averageRating | number: '1.1-1') ?? '0'" />
          <app-stat-card icon="reviews" label="Reviews received" tone="violet" [value]="rep.totalReviews" />
          <app-stat-card icon="sentiment_very_satisfied" label="5-star reviews" tone="green" [value]="fiveStars()" />
        </div>

        <div class="ur-grid-12">
          <section class="ur-card ur-pad ur-span-5"><div class="ur-card-head"><h2 class="ur-title">Ratings</h2></div>
            <app-rating-distribution [rep]="rep" /></section>
          <section class="ur-card ur-pad ur-span-7">
            <div class="ur-card-head"><h2 class="ur-title">{{ nextLabel() ? 'Road to ' + nextLabel() : 'Requirements' }}</h2></div>
            @if (nextLabel()) { <app-requirement-list [items]="requirements()" /> }
            @else { <p class="ur-muted">You meet every requirement of the highest level.</p> }
            <p class="ur-muted ladder-text">{{ ladderText }}</p>
          </section>
        </div>

        @if (history(); as h) {
          <section class="ur-card ur-pad"><div class="ur-card-head"><h2 class="ur-title">History</h2></div>
            <app-reputation-history [points]="h" /></section>
        } @else if (historyError()) { <div class="ur-card"><app-unavailable title="History unavailable" service="reputation" [error]="historyError()" (retry)="loadHistory()" /></div> }

        @if (badgeCards(); as cards) {
          <section class="ur-card ur-pad">
            <div class="ur-card-head"><h2 class="ur-title">Badges</h2></div>
            <div class="badges">
              @for (b of cards; track b.badge) {
                <div class="bdg" [class.on]="b.earned">
                  <div class="bdg-top"><mat-icon>{{ b.icon }}</mat-icon><b>{{ b.label }}</b>
                    <span class="ur-muted">{{ b.earned ? 'Earned' : 'Not yet' }}</span></div>
                  <app-requirement-list [items]="b.requirements" />
                </div>
              }
            </div>
            <p class="ur-muted ladder-text">Travelers see your earned badges on your profile.</p>
          </section>
        } @else if (badgesError()) { <div class="ur-card"><app-unavailable title="Badges unavailable" service="reputation" [error]="badgesError()" (retry)="loadBadges()" /></div> }
      } @else if (error()) {
        <div class="ur-card"><app-unavailable title="Your reputation is unavailable" service="reputation" [error]="error()" (retry)="ngOnInit()" /></div>
      } @else {
        <div class="ur-skel" style="height: 220px"></div>
        <div class="ur-grid-12"><div class="ur-skel ur-span-5" style="height: 220px"></div><div class="ur-skel ur-span-7" style="height: 220px"></div></div>
      }
    </div>
  `,
  styles: `
    .hero { display: grid; grid-template-columns: auto 1fr; gap: 24px; align-items: center; }
    .medal { width: 92px; height: 92px; border-radius: 50%; display: grid; place-items: center; color: #fff; position: relative; z-index: 1;
      background: radial-gradient(circle at 30% 25%, color-mix(in srgb, var(--c) 55%, #fff), var(--c));
      box-shadow: 0 0 0 6px #fff, 0 0 0 7px color-mix(in srgb, var(--c) 35%, transparent), 0 16px 30px -12px var(--c); }
    .medal mat-icon { font-size: 46px; width: 46px; height: 46px; }
    .who { display: flex; flex-direction: column; gap: 6px; }
    .row { display: flex; align-items: center; gap: 12px; }
    .lvl { font-size: 32px; font-weight: 700; letter-spacing: -0.02em; color: #101828; }
    .ladder { grid-column: 1 / -1; margin-top: 8px; position: relative; z-index: 1; }
    .tiles { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 16px; }
    .badges { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 16px; }
    .bdg { padding: 16px; border-radius: 14px; border: 1px solid #eef0f4; background: #f8f9fb; }
    .bdg.on { background: #f0fbf4; border-color: #b6e8c8; }
    .bdg-top { display: flex; align-items: center; gap: 8px; color: #101828; } .bdg-top span { margin-left: auto; font-size: 13px; }
    .bdg-top mat-icon { color: #98a2b3; } .bdg.on .bdg-top mat-icon { color: #12a150; }
    .ladder-text { margin: 16px 0 0; line-height: 1.5; }
  `,
})
export class GuideReputationPage implements OnInit {
  private readonly api = inject(UsersApi);
  protected readonly store = inject(CurrentUserStore);
  protected readonly rep = signal<Reputation | null>(null);
  protected readonly history = signal<ReputationPoint[] | null>(null);
  protected readonly error = signal<unknown>(null);
  protected readonly historyError = signal<unknown>(null);
  protected readonly badgesError = signal<unknown>(null);
  private readonly guideBadges = signal<GuideBadges | null>(null);
  protected readonly badgeCards = computed(() => {
    const r = this.rep(), g = this.guideBadges();
    return r && g ? GUIDE_BADGES.map((b) => ({
      ...b, earned: g.badges.includes(b.badge),
      requirements: guideBadgeRequirements(b.badge, r.totalReviews, r.averageRating, g.completedBookings),
    })) : null;
  });
  private readonly level = computed(() => this.store.user()?.trustLevel ?? 'NEWCOMER');
  protected readonly levelLabel = computed(() => label(this.level()));
  protected readonly color = computed(() => TRUST_LEVEL_COLORS[this.level()]);
  protected readonly icon = computed(() => LEVEL_ICONS[this.level()]);
  protected readonly currentIndex = computed(() => TRUST_LEVELS.findIndex((l) => l.level === this.level()));
  protected readonly fiveStars = computed(() => Number(this.rep()?.distribution?.['5'] ?? 0));
  protected readonly nextLabel = computed(() => { const n = nextTrustLevel(this.level()); return n ? label(n.level) : null; });
  protected readonly nextExperiences = computed(() => nextTrustLevel(this.level())?.minExperiences ?? 0);
  protected readonly requirements = computed(() => {
    const r = this.rep();
    return r ? trustLevelRequirements(this.level(), r.totalReviews, r.averageRating) : [];
  });
  protected readonly ladder: LadderStep[] = TRUST_LEVELS.map((l) => ({
    label: label(l.level), icon: LEVEL_ICONS[l.level], color: TRUST_LEVEL_COLORS[l.level],
    hint: l.minReviews ? `${l.minReviews} reviews · ${l.minAverage.toFixed(1)}★` : 'start',
  }));
  protected readonly ladderText = TRUST_LEVELS.slice(1)
    .map((l) => `${label(l.level)}: ${l.minReviews} reviews, avg ${l.minAverage}, ${l.minExperiences} exp.`).join(' · ');

  ngOnInit(): void {
    this.error.set(null);
    this.api.reputation(this.store.id()!).subscribe({ next: (r) => this.rep.set(r), error: (e) => this.error.set(e) });
    this.loadHistory();
    this.loadBadges();
  }

  loadHistory(): void {
    this.historyError.set(null);
    this.api.reputationHistory(this.store.id()!).subscribe({ next: (h) => this.history.set(h), error: (e) => this.historyError.set(e) });
  }

  loadBadges(): void {
    this.badgesError.set(null);
    this.api.guideBadges(this.store.id()!).subscribe({ next: (b) => this.guideBadges.set(b), error: (e) => this.badgesError.set(e) });
  }
}
