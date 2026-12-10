import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { PageHeader } from '@shared/ui/page-header';
import { ToastService } from '@shared/ui/toast.service';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { Reputation } from '../data-access/models';
import { label, nextTrustLevel, TRUST_LEVELS, trustLevelRequirements } from '../data-access/levels';
import { TrustLevelBadge } from '../ui/level-badges';
import { RatingDistribution } from '../ui/rating-distribution';
import { RequirementList } from '../ui/requirement-list';

/** GET /api/users/{me}/reputation · PUT /api/users/{me}/trust-level */
@Component({
  selector: 'app-guide-reputation',
  imports: [RouterLink, MatCardModule, MatButtonModule, PageHeader, TrustLevelBadge, RatingDistribution, RequirementList],
  template: `
    <div class="page">
      <app-page-header title="My reputation" subtitle="Your trust level is recomputed after each new review">
        <a mat-stroked-button routerLink="/app/account/guide/reviews">Reviews about me</a>
        <button mat-flat-button (click)="recompute()" [disabled]="busy()">Recompute trust level</button>
      </app-page-header>
      @if (rep(); as rep) {
        <div class="row">
          <mat-card class="grow card">
            <div class="level-header">
              <div>
                <div class="muted">Trust level</div>
                <div class="level">{{ levelLabel() }}</div>
              </div>
              <app-trust-level-badge [level]="store.user()!.trustLevel" />
            </div>
            @if (nextLabel(); as n) {
              <div class="muted">Next level: {{ n }} (also needs {{ nextExperiences() }} reviewed experience(s) still published)</div>
              <app-requirement-list [items]="requirements()" />
            } @else { <div class="muted">Highest level reached</div> }
          </mat-card>
          <mat-card class="grow card"><app-rating-distribution [rep]="rep" /></mat-card>
        </div>
        <p class="muted">Levels: {{ ladder }}</p>
      } @else {
        <div class="row">
          <div class="grow skeleton" style="height: 180px"></div>
          <div class="grow skeleton" style="height: 180px"></div>
        </div>
      }
    </div>
  `,
  styles: `
    .card { padding: 24px; display: flex; flex-direction: column; gap: 8px; border-radius: 16px; }
    .level-header { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
    .level { font-size: 30px; font-weight: 700; }
  `,
})
export class GuideReputationPage implements OnInit {
  private readonly api = inject(UsersApi);
  protected readonly store = inject(CurrentUserStore);
  private readonly toast = inject(ToastService);
  protected readonly rep = signal<Reputation | null>(null);
  protected readonly busy = signal(false);
  private readonly level = computed(() => this.store.user()?.trustLevel ?? 'NEWCOMER');
  protected readonly levelLabel = computed(() => label(this.level()));
  protected readonly nextLabel = computed(() => { const n = nextTrustLevel(this.level()); return n ? label(n.level) : null; });
  protected readonly nextExperiences = computed(() => nextTrustLevel(this.level())?.minExperiences ?? 0);
  protected readonly requirements = computed(() => {
    const r = this.rep();
    return r ? trustLevelRequirements(this.level(), r.totalReviews, r.averageRating) : [];
  });
  protected readonly ladder = TRUST_LEVELS.slice(1)
    .map((l) => `${label(l.level)} (${l.minReviews} reviews, avg ${l.minAverage}, ${l.minExperiences} exp.)`).join(' \u2192 ');

  ngOnInit(): void {
    this.api.reputation(this.store.id()!).subscribe((r) => this.rep.set(r));
  }

  recompute(): void {
    const before = this.level();
    this.busy.set(true);
    this.api.recomputeTrustLevel(this.store.id()!).subscribe({
      next: (u) => {
        this.store.set(u);
        this.busy.set(false);
        this.toast.success(u.trustLevel === before ? `Trust level unchanged: ${label(u.trustLevel)}` : `New trust level: ${label(u.trustLevel)}`);
      },
      error: () => this.busy.set(false),
    });
  }
}
