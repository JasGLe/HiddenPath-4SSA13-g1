import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { ReviewsApi } from '../data-access/reviews.api';
import { Review } from '../data-access/models';
import { StarRating } from './star-rating';
import { ReportDialog } from './report-dialog';

/** Paginated reviews about one guide (GET /api/reviews?guideId=), with a Report button per review. */
@Component({
  selector: 'app-guide-reviews-table',
  imports: [DatePipe, MatTableModule, MatPaginatorModule, MatButtonModule, StarRating],
  template: `
    @if (total() === 0) {
      <p class="muted empty">No reviews yet.</p>
    } @else {
      <div class="table-box">
        <table mat-table [dataSource]="rows()" class="full">
          <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'mediumDate' }}</td></ng-container>
          <ng-container matColumnDef="author"><th mat-header-cell *matHeaderCellDef>Traveler</th><td mat-cell *matCellDef="let r">{{ r.authorName }}</td></ng-container>
          <ng-container matColumnDef="rating"><th mat-header-cell *matHeaderCellDef>Rating</th><td mat-cell *matCellDef="let r"><app-star-rating [value]="r.rating" /></td></ng-container>
          <ng-container matColumnDef="comment"><th mat-header-cell *matHeaderCellDef>Comment</th><td mat-cell *matCellDef="let r">{{ r.comment || '–' }}</td></ng-container>
          <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
            <td mat-cell *matCellDef="let r"><button mat-button (click)="report(r)">Report</button></td></ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols"></tr>
        </table>
      </div>
      <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
    }
  `,
  styles: `.empty { padding: 16px; }`,
})
export class GuideReviewsTable {
  readonly guideId = input.required<string>();
  private readonly api = inject(ReviewsApi);
  private readonly dialog = inject(MatDialog);
  protected readonly cols = ['date', 'author', 'rating', 'comment', 'actions'];
  protected readonly rows = signal<Review[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected size = 10;

  constructor() {
    effect(() => { this.guideId(); untracked(() => { this.page.set(0); this.load(); }); });
  }

  load(): void {
    this.api.search({ guideId: this.guideId(), page: this.page(), size: this.size })
      .subscribe((p) => { this.rows.set(p.content); this.total.set(p.totalElements); });
  }

  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  report(r: Review): void {
    const subject = `${r.rating}★ by ${r.authorName}: "${(r.comment ?? '').slice(0, 80)}"`;
    this.dialog.open(ReportDialog, { data: { targetType: 'REVIEW', targetId: r.id, subject } });
  }
}
