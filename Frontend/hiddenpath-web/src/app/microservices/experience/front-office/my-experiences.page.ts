import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { CurrentUserStore } from '@ms/user-reputation';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { EmptyState } from '@shared/ui/empty-state';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Experience } from '../data-access/models';
import { ExperienceStatusChip } from '../ui/experience-status';

/** GET /api/experiences?guideId=me, publish and delete. */
@Component({
  selector: 'app-my-experiences',
  imports: [CurrencyPipe, RouterLink, MatButtonModule, MatIconModule, EmptyState, ExperienceStatusChip],
  template: `
    <div class="ex-page">
      <section class="ex-hero">
        <div class="ex-hero-row">
          <div>
            <span class="ex-kicker">Guide space</span>
            <h1 class="ex-hero-title">My experiences</h1>
            <p class="ex-muted">Create, edit and submit your experiences for review</p>
          </div>
          <a mat-flat-button routerLink="/app/experiences/new"><mat-icon>add</mat-icon> New experience</a>
        </div>
        @if (!loading()) {
          <div class="ex-stats">
            <div class="ex-stat"><div class="ex-stat-value">{{ items().length }}</div><div class="ex-stat-label">Total</div></div>
            <div class="ex-stat"><div class="ex-stat-value">{{ publishedCount() }}</div><div class="ex-stat-label">Published</div></div>
            <div class="ex-stat"><div class="ex-stat-value">{{ items().length - publishedCount() }}</div><div class="ex-stat-label">Not published</div></div>
          </div>
        }
      </section>

      @if (loading()) {
        <div class="ex-grid">@for (s of skeletons; track s) { <div class="ex-skel"></div> }</div>
      } @else if (items().length === 0) {
        <app-empty-state icon="tour" message="You have not created any experience yet." />
      } @else {
        <div class="ex-grid ex-stagger">
          @for (e of items(); track e.id) {
            <article class="ex-card ex-lift">
              <div class="ex-cover ex-cover-sm">
                @if (e.coverImageUrl) { <img [src]="e.coverImageUrl" [alt]="e.title" loading="lazy" /> }
                @else { <mat-icon>landscape</mat-icon> }
                @if (e.categoryName) { <span class="ex-chip">{{ e.categoryName }}</span> }
              </div>
              <div class="ex-body">
                <h3 class="ex-card-title">{{ e.title }}</h3>
                <p class="ex-loc"><mat-icon>place</mat-icon>{{ e.city }}</p>
                <div class="ex-status-row">
                  <app-experience-status [status]="e.status" />
                  <strong class="ex-price">{{ e.price | currency: 'EUR' }}</strong>
                </div>
              </div>
              <div class="ex-card-actions">
                <a mat-button [routerLink]="['/app/experiences', e.id]">View</a>
                @if (canEdit(e)) { <a mat-button [routerLink]="['/app/experiences', e.id, 'edit']">Edit</a> }
                @if (canSubmit(e)) { <button mat-flat-button (click)="submit(e)">Submit for review</button> }
                @if (canEdit(e)) { <button mat-button class="ex-danger" (click)="remove(e)">Delete</button> }
              </div>
            </article>
          }
        </div>
      }
    </div>
  `,
})
export class MyExperiencesPage implements OnInit {
  private readonly api = inject(ExperiencesApi);
  private readonly me = inject(CurrentUserStore);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);

  protected readonly skeletons = [1, 2, 3];
  protected readonly items = signal<Experience[]>([]);
  protected readonly loading = signal(true);
  protected readonly publishedCount = computed(() => this.items().filter((e) => e.status === 'PUBLISHED').length);

  async ngOnInit(): Promise<void> {
    try { await this.me.load(); } catch { /* handled by interceptor */ }
    const guideId = this.me.id();
    if (!guideId) { this.loading.set(false); return; }
    this.api.search({ guideId, size: 100, sort: 'title,asc' }).subscribe({
      next: (p) => { this.items.set(p.content); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  protected canEdit(e: Experience): boolean {
    return e.status !== 'PENDING_REVIEW' && e.status !== 'ARCHIVED';
  }

  protected canSubmit(e: Experience): boolean {
    return e.status === 'DRAFT' || e.status === 'REJECTED';
  }

  protected submit(e: Experience): void {
    this.api.submit(e.id).subscribe((r) => {
      this.items.update((list) => list.map((x) => (x.id === e.id ? { ...x, status: r.status } : x)));
      this.toast.success('Submitted for review');
      const guideId = this.me.id();
      if (guideId) {
        setTimeout(() => this.api.search({ guideId, size: 100, sort: 'title,asc' }).subscribe((p) => this.items.set(p.content)), 1500);
      }
    });
  }

  protected async remove(e: Experience): Promise<void> {
    const ok = await this.confirm.ask({
      title: 'Delete experience', message: `Delete "${e.title}"?`, confirmLabel: 'Delete', danger: true,
    });
    if (!ok) return;
    this.api.delete(e.id).subscribe(() => {
      this.items.update((list) => list.filter((x) => x.id !== e.id));
      this.toast.success('Experience deleted');
    });
  }
}