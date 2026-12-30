import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Experience, ExperienceStatus } from '../data-access/models';
import { STATUS_LABEL } from '../data-access/status';
import { ExEmpty } from '../ui/ex-empty';
import { ExperienceStatusChip } from '../ui/experience-status';

/** Kept exported here for the existing imports; the labels now live in data-access/status.ts. */
export { STATUS_LABEL };

/** GET /api/experiences/mine (guide from the JWT): submit, edit, delete, rejection reason. */
@Component({
  selector: 'app-my-experiences',
  imports: [CurrencyPipe, RouterLink, MatButtonModule, MatIconModule, ExEmpty, ExperienceStatusChip],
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
        <div class="ex-state">
          @if (error()) {
            <app-ex-empty icon="cloud_off" tone="error" title="Something went wrong" message="Your experiences could not be loaded.">
              <button mat-flat-button type="button" (click)="reload()"><mat-icon aria-hidden="true">refresh</mat-icon> Retry</button>
            </app-ex-empty>
          } @else {
            <app-ex-empty icon="tour" title="No experience yet" message="You have not created any experience yet. Describe your first one: it starts as a draft.">
              <a mat-flat-button routerLink="/app/experiences/new"><mat-icon aria-hidden="true">add</mat-icon> New experience</a>
            </app-ex-empty>
          }
          </div>
      } @else {
        <div class="ex-grid ex-stagger">
          @for (e of items(); track e.id) {
            <article class="ex-card ex-lift">
              <div class="ex-cover">
                <app-experience-status [status]="e.status" [floating]="true" />
                @if (e.categoryName) { <span class="ex-chip">{{ e.categoryName }}</span> }
                @if (e.coverImageUrl && !brokenImages().has(e.id)) {
                  <img [src]="e.coverImageUrl" [alt]="'Cover of ' + e.title" loading="lazy" (error)="onImageError(e.id)" />
                } @else {
                  <div class="my-cover-empty" role="img" [attr.aria-label]="'No photo for ' + e.title">
                    <mat-icon aria-hidden="true">landscape</mat-icon>
                    <span>{{ e.coverImageUrl ? 'Photo unavailable' : 'No photo yet' }}</span>
                  </div>
                }
              </div>
              <div class="ex-body">
                <h3 class="ex-card-title">{{ e.title }}</h3>
                <p class="ex-loc"><mat-icon aria-hidden="true">place</mat-icon>{{ e.city }}</p>
                <div class="ex-meta">
                  <span><mat-icon aria-hidden="true">schedule</mat-icon>{{ e.durationMinutes }} min</span>
                  <span><mat-icon aria-hidden="true">group</mat-icon>up to {{ e.maxParticipants }}</span>
                  <strong class="ex-price my-price">{{ e.price | currency: 'EUR' }}</strong>
                </div>
                @if (e.status === 'REJECTED') {
                  <p class="ex-reject" role="note"><mat-icon aria-hidden="true">report</mat-icon><span><strong>Rejected:</strong> {{ e.rejectionReason || 'no reason given' }}</span></p>
                }
              </div>
              <div class="ex-card-actions" role="group" [attr.aria-label]="'Actions for ' + e.title">
                <a mat-button [routerLink]="['/app/experiences', e.id]">View</a>
                @if (canEdit(e)) { <a mat-button [routerLink]="['/app/experiences', e.id, 'edit']">Edit</a> }
                <a mat-button [routerLink]="['/app/experiences', e.id, 'insights']">Insights</a>
                @if (canSubmit(e)) {
                  <button mat-flat-button type="button" (click)="submit(e)" [disabled]="submitting().has(e.id)"
                          [attr.aria-busy]="submitting().has(e.id)" [attr.aria-label]="'Submit ' + e.title + ' for review'">
                    {{ submitting().has(e.id) ? 'Submitting...' : 'Submit for review' }}
                  </button>
                }
                @if (canEdit(e)) { <button mat-button type="button" class="ex-danger" (click)="remove(e)" [attr.aria-label]="'Delete ' + e.title">Delete</button> }
              </div>
            </article>
          }
        </div>
      }
    </div>
  `,
  styles: `
    .ex-reject { display: flex; gap: 6px; align-items: flex-start; margin: 6px 0 0; padding: 8px 10px; border-radius: 12px;
      font-size: 13px; background: var(--ex-rose-soft); color: var(--ex-rose-ink); }
    .ex-reject .mat-icon { font-size: 18px; width: 18px; height: 18px; flex-shrink: 0; }
    .my-cover-empty { display: flex; flex-direction: column; align-items: center; gap: 4px; font-size: 13px; }
    .my-price { margin-left: auto; font-size: 16px; }
    .ex-card-actions .ex-danger { margin-left: auto; }
    @media (max-width: 640px) { .ex-grid { grid-template-columns: 1fr; } }
  `,
})
export class MyExperiencesPage implements OnInit {
  private readonly api = inject(ExperiencesApi);
  private readonly destroyRef = inject(DestroyRef);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);

  protected readonly skeletons = [1, 2, 3];
  protected readonly items = signal<Experience[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  /** Experiences whose cover photo failed to load: show the placeholder instead. */
  /** Experiences being submitted: their button stays disabled until the answer. */
  protected readonly submitting = signal<ReadonlySet<string>>(new Set());
  protected readonly brokenImages = signal<ReadonlySet<string>>(new Set());
  protected readonly publishedCount = computed(() => this.items().filter((e) => e.status === 'PUBLISHED').length);

  ngOnInit(): void {
    this.reload();
  }

  reload(): void {
    this.loading.set(true);
    this.error.set(false);
    this.api.mine({ size: 100, sort: 'title,asc' }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (p) => { this.items.set(p.content); this.loading.set(false); },
      error: () => { this.loading.set(false); this.error.set(true); },
    });
  }

  protected onImageError(id: string): void {
    this.brokenImages.update((set) => new Set(set).add(id));
  }

  protected canEdit(e: Experience): boolean {
    return e.status !== 'PENDING_REVIEW' && e.status !== 'ARCHIVED';
  }

  /** Only a draft can be submitted from this page. */
  canSubmit(e: Experience): boolean {
    return e.status === 'DRAFT';
  }

  protected statusLabel(status: ExperienceStatus): string {
    return STATUS_LABEL[status] ?? status;
  }

  submit(e: Experience): void {
    if (!this.canSubmit(e) || this.submitting().has(e.id)) { return; }
    this.setSubmitting(e.id, true);
    // errors (409 "only a draft can be submitted", 403...) are shown by experienceErrorsInterceptor
    this.api.submit(e.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (r) => {
        this.setSubmitting(e.id, false);
        this.items.update((list) => list.map((x) => (x.id === e.id ? { ...x, status: r.status, rejectionReason: null } : x)));
        this.toast.success('Submitted for review');
        // automatic review is asynchronous (RabbitMQ): refresh to show PUBLISHED / REJECTED
        setTimeout(() => this.reload(), 2000);
      },
      error: () => {
        this.setSubmitting(e.id, false);
        this.reload();
      },
    });
  }

  private setSubmitting(id: string, on: boolean): void {
    this.submitting.update((set) => {
      const next = new Set(set);
      if (on) { next.add(id); } else { next.delete(id); }
      return next;
    });
  }

  protected async remove(e: Experience): Promise<void> {
    const ok = await this.confirm.ask({
      title: 'Delete experience', message: `Delete "${e.title}"?`, confirmLabel: 'Delete', danger: true,
    });
    if (!ok) return;
    this.api.delete(e.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      this.items.update((list) => list.filter((x) => x.id !== e.id));
      this.toast.success('Experience deleted');
    });
  }
}