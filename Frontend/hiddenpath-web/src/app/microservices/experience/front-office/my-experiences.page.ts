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
import { Experience } from '../data-access/models';
import { ExperienceStatusChip } from '../ui/experience-status';

/** GET /api/experiences/mine (guide from the JWT): submit, edit, delete, rejection reason. */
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
              <div class="ex-cover ex-cover-sm">
                @if (e.coverImageUrl) { <img [src]="e.coverImageUrl" [alt]="'Cover of ' + e.title" loading="lazy" /> }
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
                @if (e.status === 'REJECTED') {
                  <p class="ex-reject" role="note"><strong>Rejected:</strong> {{ e.rejectionReason || 'no reason given' }}</p>
                }
              </div>
              <div class="ex-card-actions">
                <a mat-button [routerLink]="['/app/experiences', e.id]">View</a>
                @if (canEdit(e)) { <a mat-button [routerLink]="['/app/experiences', e.id, 'edit']">Edit</a> }
                @if (canSubmit(e)) { <button mat-flat-button type="button" (click)="submit(e)" [attr.aria-label]="'Submit ' + e.title + ' for review'">Submit for review</button> }
                @if (canEdit(e)) { <button mat-button type="button" class="ex-danger" (click)="remove(e)" [attr.aria-label]="'Delete ' + e.title">Delete</button> }
              </div>
            </article>
          }
        </div>
      }
    </div>
  `,
  styles: `.ex-reject { margin: 6px 0 0; font-size: 13px; color: var(--mat-sys-error); }`,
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

  protected canEdit(e: Experience): boolean {
    return e.status !== 'PENDING_REVIEW' && e.status !== 'ARCHIVED';
  }

  protected canSubmit(e: Experience): boolean {
    return e.status === 'DRAFT' || e.status === 'REJECTED';
  }

  protected submit(e: Experience): void {
    this.api.submit(e.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe((r) => {
      this.items.update((list) => list.map((x) => (x.id === e.id ? { ...x, status: r.status, rejectionReason: null } : x)));
      this.toast.success('Submitted for review');
      // automatic review is asynchronous (RabbitMQ): refresh to show PUBLISHED / REJECTED
      setTimeout(() => this.reload(), 2000);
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