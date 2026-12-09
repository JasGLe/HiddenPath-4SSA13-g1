import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { PageHeader } from '@shared/ui/page-header';
import { EmptyState } from '@shared/ui/empty-state';
import { UsersApi } from '../data-access/users.api';
import { ReviewableExperience } from '../data-access/models';
import { ReviewDialog } from '../ui/review-dialog';

/** GET /api/users/me/reviewable-experiences -> review dialog -> POST /api/reviews */
@Component({
  selector: 'app-to-review',
  imports: [DatePipe, MatCardModule, MatButtonModule, MatProgressSpinnerModule, PageHeader, EmptyState],
  template: `
    <div class="page">
      <app-page-header title="Experiences to review" subtitle="Completed, still published, and not reviewed yet" />
      @if (loading()) { <mat-spinner diameter="40" /> }
      @else if (items().length === 0) {
        <app-empty-state icon="rate_review" message="Nothing left to review. Thanks for sharing your experiences!" />
      } @else {
        <div class="grid">
          @for (e of items(); track e.bookingId) {
            <mat-card class="card">
              <mat-card-header>
                <mat-card-title>{{ e.title }}</mat-card-title>
                <mat-card-subtitle>{{ e.city }} · booked {{ e.bookingDate | date: 'mediumDate' }}</mat-card-subtitle>
              </mat-card-header>
              <mat-card-actions align="end">
                <button mat-flat-button (click)="review(e)">Write a review</button>
              </mat-card-actions>
            </mat-card>
          }
        </div>
      }
    </div>
  `,
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 16px; } .card { display: flex; flex-direction: column; justify-content: space-between; }`,
})
export class ToReviewPage implements OnInit {
  private readonly api = inject(UsersApi);
  private readonly dialog = inject(MatDialog);
  protected readonly items = signal<ReviewableExperience[]>([]);
  protected readonly loading = signal(true);

  ngOnInit(): void {
    this.api.reviewableExperiences().subscribe({
      next: (list) => { this.items.set(list); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  review(e: ReviewableExperience): void {
    this.dialog.open(ReviewDialog, { data: e }).afterClosed().subscribe((created) => {
      if (created) this.items.update((list) => list.filter((x) => x.bookingId !== e.bookingId));
    });
  }
}
