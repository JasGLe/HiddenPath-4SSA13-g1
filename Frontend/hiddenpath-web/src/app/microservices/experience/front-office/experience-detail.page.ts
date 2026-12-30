import { Component, computed, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { ExEmpty } from '../ui/ex-empty';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { BookingReadiness, Experience, GuideReputationView } from '../data-access/models';
import { ExperienceSession } from '../data-access/session';
import { ExperienceStatusChip } from '../ui/experience-status';

/** GET /api/experiences/:id + guide reputation + booking readiness. Owner/admin: edit, submit, delete. */
@Component({
  selector: 'app-experience-detail',
  imports: [
    CurrencyPipe, DecimalPipe, RouterLink, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule,
    MatInputModule, ExEmpty, ExperienceStatusChip,
  ],
  template: `
    <div class="ex-page">
      @if (loading()) {
        <div class="ex-skel-stack" role="status" aria-live="polite" aria-label="Loading the experience">
          <div class="ex-skel ex-skel-head"></div>
          <div class="ex-grid-12">
            <div class="ex-skel ex-skel-main ex-span-8"></div>
            <div class="ex-skel ex-skel-side ex-span-4"></div>
          </div>
        </div>
      } @else if (exp(); as e) {
        <a class="ex-back" routerLink="/app/experiences"><mat-icon aria-hidden="true">arrow_back</mat-icon> Back to experiences</a>

        <div class="ex-detail-head">
          <div class="ex-head-text">
            <span class="ex-kicker">{{ e.categoryName || 'Experience' }}</span>
            <h1 class="ex-detail-title">{{ e.title }}</h1>
            <div class="ex-sub">
              <span><mat-icon aria-hidden="true">place</mat-icon> {{ e.city }}</span>
              <app-experience-status [status]="e.status" />
            </div>
          </div>
          @if (canManage()) {
            <div class="ex-actions">
              @if (canSubmit()) {
                <button mat-flat-button type="button" (click)="submitForReview()" [disabled]="submitting()">
                  <mat-icon aria-hidden="true">send</mat-icon> {{ submitting() ? 'Submitting...' : 'Submit for review' }}
                </button>
              }
              <a mat-stroked-button [routerLink]="['/app/experiences', e.id, 'insights']"><mat-icon aria-hidden="true">insights</mat-icon> Insights</a>
              @if (canEdit()) {
                <a mat-stroked-button [routerLink]="['/app/experiences', e.id, 'edit']"><mat-icon aria-hidden="true">edit</mat-icon> Edit</a>
                <button mat-stroked-button type="button" class="ex-danger" (click)="remove()"><mat-icon aria-hidden="true">delete</mat-icon> Delete</button>
              }
            </div>
          }
        </div>

        @if (e.status === 'REJECTED') {
          <div class="ex-callout ex-tone-rose" role="alert">
            <div class="ex-icon-tile"><mat-icon aria-hidden="true">report</mat-icon></div>
            <div>
              <strong>Rejected by the review.</strong>
              <p>Reason: {{ e.rejectionReason || 'not specified' }}</p>
              <p class="ex-muted">Edit the experience, then submit it again.</p>
            </div>
          </div>
        } @else if (e.status === 'PENDING_REVIEW') {
          <div class="ex-callout ex-tone-amber" role="status">
            <div class="ex-icon-tile"><mat-icon aria-hidden="true">hourglass_top</mat-icon></div>
            <div><strong>Waiting for the automatic review...</strong><p>The result appears here and in your notifications.</p></div>
          </div>
        }

        <div class="ex-grid-12">
          <div class="ex-panel ex-span-8">
            <div class="ex-detail-cover">
              @if (e.coverImageUrl && !coverBroken()) { <img [src]="e.coverImageUrl" [alt]="'Cover of ' + e.title" (error)="coverBroken.set(true)" /> }
              @else { <mat-icon aria-hidden="true">landscape</mat-icon> }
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
              <div class="ex-tiles ex-tiles-gap">
                <div class="ex-tile">
                  <div class="ex-icon-tile"><mat-icon aria-hidden="true">schedule</mat-icon></div>
                  <div><div class="ex-tile-label">Duration</div><div class="ex-tile-value">{{ e.durationMinutes }} min</div></div>
                </div>
                <div class="ex-tile">
                  <div class="ex-icon-tile"><mat-icon aria-hidden="true">group</mat-icon></div>
                  <div><div class="ex-tile-label">Group size</div><div class="ex-tile-value">Up to {{ e.maxParticipants }} people</div></div>
                </div>
              </div>
            </div>

            <div class="ex-panel ex-pad" aria-live="polite">
              <h2 class="ex-section-title">Your guide</h2>
              @if (reputation(); as r) {
                <p class="ex-rating">
                  <mat-icon aria-hidden="true">star</mat-icon>
                  {{ r.reputation.totalReviews === 0 ? 'No review yet' : (r.reputation.averageRating | number: '1.1-1') + ' / 5' }}
                  @if (r.reputation.totalReviews > 0) { <span class="ex-muted">({{ r.reputation.totalReviews }} reviews)</span> }
                </p>
              } @else if (reputationError()) {
                <p class="ex-muted">Reputation unavailable for now.
                  <button mat-button type="button" (click)="loadReputation(e.id)">Retry</button></p>
              } @else {
                <p class="ex-muted">Loading the reputation...</p>
              }
              <a mat-stroked-button [routerLink]="['/app/account/users', e.guideId]"><mat-icon aria-hidden="true">person</mat-icon> View guide profile</a>
            </div>

            @if (e.status === 'PUBLISHED') {
              <form class="ex-panel ex-pad ex-form" [formGroup]="slot" (ngSubmit)="checkReadiness(e.id)" aria-label="Check availability">
                <h2 class="ex-section-title">Availability</h2>
                <mat-form-field>
                  <mat-label>Guide profile id (guide-service)</mat-label>
                  <input matInput type="number" min="1" formControlName="guideProfileId" required />
                  @if (slot.controls.guideProfileId.invalid) { <mat-error>A positive id is required.</mat-error> }
                </mat-form-field>
                <mat-form-field><mat-label>Start</mat-label><input matInput type="datetime-local" formControlName="start" required /></mat-form-field>
                <mat-form-field><mat-label>End</mat-label><input matInput type="datetime-local" formControlName="end" required /></mat-form-field>
                <button mat-stroked-button type="submit" [disabled]="slot.invalid || checking()">Check</button>
                @if (readiness(); as b) {
                  <p role="status" [class.ex-ok]="b.bookable" [class.ex-ko]="!b.bookable">
                    <mat-icon aria-hidden="true">{{ b.bookable ? 'check_circle' : 'cancel' }}</mat-icon> {{ b.reason }}
                  </p>
                }
              </form>
            }
          </aside>
        </div>
      } @else {
        <div class="ex-state">
          <app-ex-empty icon="search_off" title="Experience not found" message="This experience does not exist or is not published.">
            <a mat-stroked-button routerLink="/app/experiences">Back to experiences</a>
          </app-ex-empty>
        </div>
      }
    </div>
  `,
  styles: `
    .ex-rating { display: flex; align-items: center; gap: 6px; }
    .ex-tiles-gap { margin-top: 18px; }
    .ex-actions .mat-mdc-button-base { height: 44px; }
    .ex-detail-cover { height: auto; aspect-ratio: 16 / 9; max-height: 420px; }
    .ex-ok { color: var(--ex-green-ink); display: flex; gap: 6px; align-items: center; }
    .ex-ko { color: var(--ex-rose-ink); display: flex; gap: 6px; align-items: center; }
  `,
})
export class ExperienceDetailPage implements OnInit {
  readonly id = input.required<string>();

  private readonly api = inject(ExperiencesApi);
  private readonly session = inject(ExperienceSession);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly exp = signal<Experience | null>(null);
  protected readonly loading = signal(true);
  /** The cover photo failed to load: show the placeholder instead. */
  protected readonly coverBroken = signal(false);
  protected readonly submitting = signal(false);
  protected readonly checking = signal(false);
  protected readonly reputation = signal<GuideReputationView | null>(null);
  protected readonly reputationError = signal(false);
  protected readonly readiness = signal<BookingReadiness | null>(null);

  protected readonly canManage = computed(() => this.session.canManage(this.exp()?.guideId));
  protected readonly canEdit = computed(() => {
    const s = this.exp()?.status;
    return this.canManage() && s !== 'PENDING_REVIEW' && s !== 'ARCHIVED';
  });
  protected readonly canSubmit = computed(() => {
    const s = this.exp()?.status;
    // Same rule as "My experiences": a rejected experience is edited first (PUT turns it back into DRAFT)
    return this.canManage() && s === 'DRAFT';
  });

  protected readonly slot = this.fb.group({
    guideProfileId: this.fb.control<number | null>(null, [Validators.required, Validators.min(1)]),
    start: ['', Validators.required],
    end: ['', Validators.required],
  });

  ngOnInit(): void {
    this.load();
  }

  private load(): void {
    this.api.get(this.id()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (e) => {
        this.exp.set(e);
        this.loading.set(false);
        this.loadReputation(e.id);
      },
      error: (_: HttpErrorResponse) => this.loading.set(false),
    });
  }

  loadReputation(id: string): void {
    this.reputationError.set(false);
    this.api.guideReputation(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (r) => this.reputation.set(r),
      error: () => this.reputationError.set(true),
    });
  }

  protected checkReadiness(id: string): void {
    const v = this.slot.getRawValue();
    const iso = (s: string) => (s.length === 16 ? `${s}:00` : s);
    this.checking.set(true);
    this.api.bookingReadiness(id, Number(v.guideProfileId), iso(v.start), iso(v.end))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (b) => { this.readiness.set(b); this.checking.set(false); },
        error: () => this.checking.set(false),
      });
  }

  protected submitForReview(): void {
    const e = this.exp();
    if (!e) return;
    this.submitting.set(true);
    this.api.submit(e.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (r) => {
        this.submitting.set(false);
        this.exp.set({ ...e, status: r.status, rejectionReason: null });
        this.toast.success('Submitted for review');
        // the automatic review is asynchronous (RabbitMQ): reload a bit later to show the result
        setTimeout(() => this.load(), 2000);
      },
      error: () => this.submitting.set(false),
    });
  }

  protected async remove(): Promise<void> {
    const e = this.exp();
    if (!e) return;
    const ok = await this.confirm.ask({
      title: 'Delete experience', message: `Delete "${e.title}"? This cannot be undone.`, confirmLabel: 'Delete', danger: true,
    });
    if (!ok) return;
    this.api.delete(e.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      this.toast.success('Experience deleted');
      void this.router.navigateByUrl('/app/experiences/mine');
    });
  }
}
