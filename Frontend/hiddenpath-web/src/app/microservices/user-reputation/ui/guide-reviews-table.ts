import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { ReviewsApi } from '../data-access/reviews.api';
import { Review } from '../data-access/models';
import { StarRating } from './star-rating';
import { ReportDialog } from './report-dialog';
import { Avatar } from './avatar';
import { EmptyIllustration } from './empty-illustration';

/** Paginated reviews about one guide (GET /api/reviews?guideId=), with a Report button per review. */
@Component({
  selector: 'app-guide-reviews-table',
  imports: [DatePipe, MatIconModule, MatPaginatorModule, MatButtonModule, StarRating, Avatar, EmptyIllustration],
  template: `
    @if (loading()) {
      @for (_ of [1, 2, 3]; track $index) { <div class="ur-skel" style="height: 96px; margin-bottom: 12px"></div> }
    } @else if (total() === 0) {
      <app-empty icon="chat_bubble_outline" title="No reviews yet" message="Reviews from travelers will appear here after their experiences." />
    } @else {
      <ul class="list ur-stagger">
        @for (r of rows(); track r.id) {
          <li>
            <app-avatar [name]="r.authorName" [size]="40" />
            <div class="body">
              <div class="top">
                <b>{{ r.authorName }}</b><app-star-rating [value]="r.rating" />
                <span class="ur-muted">{{ r.createdAt | date: 'd MMM y' }}</span>
                <button mat-button class="report" (click)="report(r)"><mat-icon>outlined_flag</mat-icon> Report</button>
              </div>
              <p [class.none]="!r.comment">{{ r.comment || 'No comment left.' }}</p>
            </div>
          </li>
        }
      </ul>
      <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
    }
  `,
  styles: `
    .list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; }
    li { display: flex; gap: 14px; padding: 16px 4px; border-bottom: 1px solid #eef0f4; }
    li:last-child { border-bottom: 0; }
    .body { flex: 1; min-width: 0; }
    .top { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 12px; }
    .top b { color: #101828; font-weight: 600; }
    .report { margin-left: auto; color: #667085; }
    p { margin: 6px 0 0; color: #344054; line-height: 1.55; }
    p.none { color: #98a2b3; font-style: italic; }
    mat-paginator { background: transparent; }
  `,
})
export class GuideReviewsTable {
  readonly guideId = input.required<string>();
  private readonly api = inject(ReviewsApi);
  private readonly dialog = inject(MatDialog);
  protected readonly loading = signal(true);
  protected readonly rows = signal<Review[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected size = 10;

  constructor() {
    effect(() => { this.guideId(); untracked(() => { this.page.set(0); this.load(); }); });
  }

  load(): void {
    this.api.search({ guideId: this.guideId(), page: this.page(), size: this.size })
      .subscribe({
        next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.loading.set(false); },
        error: () => this.loading.set(false),
      });
  }

  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  report(r: Review): void {
    const subject = `${r.rating}★ by ${r.authorName}: "${(r.comment ?? '').slice(0, 80)}"`;
    this.dialog.open(ReportDialog, { data: { targetType: 'REVIEW', targetId: r.id, subject }, panelClass: 'ur-dialog' });
  }
}
