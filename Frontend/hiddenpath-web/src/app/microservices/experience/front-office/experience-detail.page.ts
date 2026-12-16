import { Component, computed, inject, input, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { CurrentUserStore } from '@ms/user-reputation';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { EmptyState } from '@shared/ui/empty-state';
import { PageHeader } from '@shared/ui/page-header';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Experience } from '../data-access/models';
import { ExperienceStatusChip } from '../ui/experience-status';

/** GET /api/experiences/:id. Owner (guide) can edit or delete. */
@Component({
  selector: 'app-experience-detail',
  imports: [CurrencyPipe, RouterLink, MatCardModule, MatButtonModule, MatProgressSpinnerModule, PageHeader, EmptyState, ExperienceStatusChip],
  template: `
    <div class="page">
      @if (loading()) { <mat-spinner diameter="40" /> }
      @else if (exp(); as e) {
        <app-page-header [title]="e.title" [subtitle]="e.city + (e.categoryName ? ' · ' + e.categoryName : '')">
          <app-experience-status [status]="e.status" />
          @if (isOwner()) {
            <a mat-stroked-button [routerLink]="['/app/experiences', e.id, 'edit']">Edit</a>
            <button mat-stroked-button (click)="remove()">Delete</button>
          }
        </app-page-header>
        <mat-card class="card">
          @if (e.coverImageUrl) { <img mat-card-image [src]="e.coverImageUrl" [alt]="e.title" /> }
          <mat-card-content>
            <p class="desc">{{ e.description }}</p>
            <p><strong>{{ e.price | currency: 'EUR' }}</strong> · {{ e.durationMinutes }} min · up to {{ e.maxParticipants }} people</p>
          </mat-card-content>
          <mat-card-actions align="end">
            <a mat-button [routerLink]="['/app/account/users', e.guideId]">View guide profile</a>
            <a mat-button routerLink="/app/experiences">Back to list</a>
          </mat-card-actions>
        </mat-card>
      } @else {
        <app-empty-state icon="search_off" message="Experience not found." />
      }
    </div>
  `,
  styles: `.card { max-width: 820px; margin-top: 16px; } .desc { white-space: pre-line; }`,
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