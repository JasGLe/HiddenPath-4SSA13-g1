import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { EmptyState } from '@shared/ui/empty-state';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Experience, ExperienceStatus } from '../data-access/models';

/** Readable badge shown instead of "Submit for review" when the experience is not a draft. */
export const STATUS_LABEL: Record<ExperienceStatus, string> = {
  DRAFT: 'Draft',
  PENDING_REVIEW: 'Pending review',
  PUBLISHED: 'Published',
  REJECTED: 'Rejected',
  ARCHIVED: 'Archived',
};

/** GET /api/experiences/mine (guide from the JWT): submit, edit, delete, rejection reason. */
@Component({
  selector: 'app-my-experiences',
  imports: [CurrencyPipe, RouterLink, MatButtonModule, MatIconModule, EmptyState],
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
        @if (error()) {
        <app-empty-state icon="cloud_off" message="Your experiences could not be loaded.">
          <button mat-stroked-button type="button" (click)="reload()">Retry</button>
        </app-empty-state>
        } @else {
        <app-empty-state icon="tour" message="You have not created any experience yet." />
        }
      } @else {
        <div class="ex-grid ex-stagger">
          @for (e of items(); track e.id) {
            <article class="ex-card ex-lift">
              <div class="ex-cover my-cover">
                @if (e.coverImageUrl && !brokenImages().has(e.id)) {
                  <img [src]="e.coverImageUrl" [alt]="'Cover of ' + e.title" loading="lazy" (error)="onImageError(e.id)" />
                } @else {
                  <div class="my-cover-empty" role="img" [attr.aria-label]="'No photo for ' + e.title">
                    <mat-icon>landscape</mat-icon>
                    <span>{{ e.coverImageUrl ? 'Photo unavailable' : 'No photo yet' }}</span>
                  </div>
                }
              </div>
              <div class="ex-body">
                @if (e.categoryName) { <span class="my-category">{{ e.categoryName }}</span> }
                <h3 class="ex-card-title">{{ e.title }}</h3>
                <p class="ex-loc"><mat-icon>place</mat-icon>{{ e.city }}</p>
                <div class="ex-status-row my-price-row">
                  <strong class="ex-price">{{ e.price | currency: 'EUR' }}</strong>
                </div>
                @if (e.status === 'REJECTED') {
                  <p class="ex-reject" role="note"><strong>Rejected:</strong> {{ e.rejectionReason || 'no reason given' }}</p>
                }
              </div>
              <div class="ex-card-actions my-actions" role="group" [attr.aria-label]="'Actions for ' + e.title">
                <a mat-button [routerLink]="['/app/experiences', e.id]">View</a>
                @if (canEdit(e)) { <a mat-button [routerLink]="['/app/experiences', e.id, 'edit']">Edit</a> }
                @if (canSubmit(e)) {
                  <button mat-flat-button type="button" (click)="submit(e)" [disabled]="submitting().has(e.id)"
                          [attr.aria-busy]="submitting().has(e.id)" [attr.aria-label]="'Submit ' + e.title + ' for review'">
                    {{ submitting().has(e.id) ? 'Submitting...' : 'Submit for review' }}
                  </button>
                } @else {
                  <span role="status" [class]="'my-state my-state-' + e.status">{{ statusLabel(e.status) }}</span>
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
    .ex-reject { margin: 6px 0 0; font-size: 13px; color: var(--mat-sys-error); }
    /* Fixed 16/9 frame: every card has the same image height, the photo is cropped (cover). */
    .my-cover { height: auto; aspect-ratio: 16 / 9; }
    .my-cover-empty { display: flex; flex-direction: column; align-items: center; gap: 4px; font-size: 13px; }
    /* Actions: own zone under the body, pinned to the bottom of the card, right-aligned. */
    .ex-card { height: 100%; }
    .ex-body { flex: 1; }
    .my-actions { margin-top: auto; align-items: center; gap: 8px; min-height: 52px; box-sizing: border-box; }
    .my-actions .mat-mdc-button-base { height: 36px; min-width: 72px; margin: 0; }
    @media (max-width: 640px) {
      .ex-grid { grid-template-columns: 1fr; }
      .my-actions { justify-content: flex-end; }
    }
    .my-price-row { justify-content: flex-end; }
    .my-state { margin-right: auto; padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; line-height: 20px; }
    .my-state-PENDING_REVIEW { background: #fff4d6; color: #8a5a00; }
    .my-state-PUBLISHED { background: #e3f7ea; color: #1b6b3f; }
    .my-state-REJECTED { background: #fde2e1; color: #a1261d; }
    .my-state-ARCHIVED { background: #e7ecf5; color: #3b4a66; }
    .my-category { align-self: flex-start; padding: 2px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; background: #e3f7ea; color: var(--ex-green, #1b7f4b); }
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