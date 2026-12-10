import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { PageHeader } from '@shared/ui/page-header';
import { EmptyState } from '@shared/ui/empty-state';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { ToastService } from '@shared/ui/toast.service';
import { ReviewsApi } from '../data-access/reviews.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { Review } from '../data-access/models';
import { StarRating } from '../ui/star-rating';

/** GET /api/reviews?authorId={me} · DELETE /api/reviews/{id} */
@Component({
  selector: 'app-my-reviews',
  imports: [DatePipe, MatTableModule, MatPaginatorModule, MatButtonModule, MatCardModule, PageHeader, EmptyState, StarRating],
  template: `
    <div class="page">
      <app-page-header title="My reviews" />
      @if (loading()) {
        <mat-card class="skeleton-card">
          @for (_ of [1,2,3]; track $index) { <div class="skeleton" style="height: 48px; margin: 8px 16px"></div> }
        </mat-card>
      } @else if (total() === 0) {
        <app-empty-state icon="reviews" message="You have not written any review yet." />
      } @else {
        <mat-card class="table-box">
          <table mat-table [dataSource]="rows()" class="full">
            <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'mediumDate' }}</td></ng-container>
            <ng-container matColumnDef="rating"><th mat-header-cell *matHeaderCellDef>Rating</th><td mat-cell *matCellDef="let r"><app-star-rating [value]="r.rating" /></td></ng-container>
            <ng-container matColumnDef="comment"><th mat-header-cell *matHeaderCellDef>Comment</th><td mat-cell *matCellDef="let r">{{ r.comment || '–' }}</td></ng-container>
            <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
              <td mat-cell *matCellDef="let r"><button mat-button class="danger" (click)="remove(r)">Delete</button></td></ng-container>
            <tr mat-header-row *matHeaderRowDef="cols"></tr>
            <tr mat-row *matRowDef="let row; columns: cols"></tr>
          </table>
          <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
        </mat-card>
      }
    </div>
  `,
  styles: `
    .skeleton-card { padding: 16px 0; border-radius: 16px; }
    .danger { color: var(--mat-sys-error); }
  `,
})
export class MyReviewsPage implements OnInit {
  private readonly api = inject(ReviewsApi);
  private readonly store = inject(CurrentUserStore);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  protected readonly cols = ['date', 'rating', 'comment', 'actions'];
  protected readonly rows = signal<Review[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly loading = signal(true);
  protected size = 10;

  ngOnInit(): void { this.load(); }

  load(): void {
    this.api.search({ authorId: this.store.id(), page: this.page(), size: this.size }).subscribe({
      next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  async remove(r: Review): Promise<void> {
    if (!(await this.confirm.ask({ title: 'Delete this review?', message: 'The guide\'s rating will be updated.', confirmLabel: 'Delete', danger: true }))) return;
    this.api.delete(r.id).subscribe(() => { this.toast.success('Review deleted'); this.load(); });
  }
}
