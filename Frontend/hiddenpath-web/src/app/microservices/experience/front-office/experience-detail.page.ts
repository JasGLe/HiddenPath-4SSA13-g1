import { Component, computed, inject, input, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { CurrentUserStore } from '@ms/user-reputation';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { EmptyState } from '@shared/ui/empty-state';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Experience } from '../data-access/models';
import { ExperienceStatusChip } from '../ui/experience-status';

/** GET /api/experiences/:id. Owner (guide) can edit or delete. */
@Component({
  selector: 'app-experience-detail',
  imports: [CurrencyPipe, RouterLink, MatButtonModule, MatIconModule, EmptyState, ExperienceStatusChip],
  template: `
    <div class="ex-page">
      @if (loading()) {
        <div class="ex-skel" style="height: 90px"></div>
        <div class="ex-grid-12">
          <div class="ex-skel ex-span-8" style="height: 420px"></div>
          <div class="ex-skel ex-span-4" style="height: 300px"></div>
        </div>
      } @else if (exp(); as e) {
        <a class="ex-back" routerLink="/app/experiences"><mat-icon>arrow_back</mat-icon> Back to experiences</a>

        <div class="ex-detail-head">
          <div class="ex-head-text">
            <span class="ex-kicker">{{ e.categoryName || 'Experience' }}</span>
            <h1 class="ex-detail-title">{{ e.title }}</h1>
            <div class="ex-sub">
              <span><mat-icon>place</mat-icon> {{ e.city }}</span>
              <app-experience-status [status]="e.status" />
            </div>
          </div>
          @if (isOwner()) {
            <div class="ex-actions">
              <a mat-stroked-button [routerLink]="['/app/experiences', e.id, 'edit']"><mat-icon>edit</mat-icon> Edit</a>
              <button mat-stroked-button (click)="remove()"><mat-icon>delete</mat-icon> Delete</button>
            </div>
          }
        </div>

        <div class="ex-grid-12">
          <div class="ex-panel ex-span-8">
            <div class="ex-detail-cover">
              @if (e.coverImageUrl) { <img [src]="e.coverImageUrl" [alt]="e.title" /> }
              @else { <mat-icon>landscape</mat-icon> }
            </div>
            <div class="ex-pad">
              <h2 class="ex-section-title">About this experience</h2>
              <p class="ex-desc">{{ e.description }}</p>
            </div>
          </div>

          <aside class="ex-side ex-span-4">
            <div class="ex-panel ex-pad">
              <span class="ex-kicker">Price per person</span>
              <div class="ex-price-big">{{ e.price | currency: 'EUR' }}</div>
              <div class="ex-tiles" style="margin-top: 18px">
                <div class="ex-tile">
                  <div class="ex-icon-tile"><mat-icon>schedule</mat-icon></div>
                  <div><div class="ex-tile-label">Duration</div><div class="ex-tile-value">{{ e.durationMinutes }} min</div></div>
                </div>
                <div class="ex-tile">
                  <div class="ex-icon-tile"><mat-icon>group</mat-icon></div>
                  <div><div class="ex-tile-label">Group size</div><div class="ex-tile-value">Up to {{ e.maxParticipants }} people</div></div>
                </div>
                <div class="ex-tile">
                  <div class="ex-icon-tile"><mat-icon>place</mat-icon></div>
                  <div><div class="ex-tile-label">Location</div><div class="ex-tile-value">{{ e.city }}</div></div>
                </div>
              </div>
            </div>
            <div class="ex-panel ex-pad">
              <h2 class="ex-section-title">Your guide</h2>
              <a mat-stroked-button [routerLink]="['/app/account/users', e.guideId]"><mat-icon>person</mat-icon> View guide profile</a>
            </div>
          </aside>
        </div>
      } @else {
        <app-empty-state icon="search_off" message="Experience not found." />
      }
    </div>
  `,
})
export class ExperienceDetailPage implements OnInit {
  readonly id = input.required<string>();

  private readonly api = inject(ExperiencesApi);
  private readonly me = inject(CurrentUserStore);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  protected readonly exp = signal<Experience | null>(null);
  protected readonly loading = signal(true);
  protected readonly isOwner = computed(() => {
    const e = this.exp();
    return !!e && e.guideId === this.me.id();
  });

  ngOnInit(): void {
    this.me.load().catch(() => null);
    this.api.get(this.id()).subscribe({
      next: (e) => { this.exp.set(e); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  protected async remove(): Promise<void> {
    const e = this.exp();
    if (!e) return;
    const ok = await this.confirm.ask({
      title: 'Delete experience', message: `Delete "${e.title}"? This cannot be undone.`, confirmLabel: 'Delete', danger: true,
    });
    if (!ok) return;
    this.api.delete(e.id).subscribe(() => {
      this.toast.success('Experience deleted');
      this.router.navigateByUrl('/app/experiences/mine');
    });
  }
}