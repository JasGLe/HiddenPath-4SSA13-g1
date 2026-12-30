import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { PageHeader } from '@shared/ui/page-header';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { StatusChip } from '@shared/ui/status-chip';
import { ToastService } from '@shared/ui/toast.service';
import { ReviewsApi } from '../data-access/reviews.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { Review } from '../data-access/models';
import { StarRating } from '../ui/star-rating';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';

/** GET /api/reviews?authorId={me} · DELETE /api/reviews/{id} */
@Component({
  selector: 'app-my-reviews',
  imports: [DatePipe, RouterLink, MatIconModule, MatPaginatorModule, MatButtonModule, PageHeader, StatusChip, StarRating, EmptyIllustration, Unavailable],
  template: `
    <div class="ur-page">
      <app-page-header title="My reviews" [subtitle]="total() ? total() + ' review' + (total() === 1 ? '' : 's') + ' written' : 'Reviews you wrote after your experiences'">
        <a mat-stroked-button routerLink="/app/account/traveler/to-review"><mat-icon>add_comment</mat-icon> Write a review</a>
      </app-page-header>
      @if (loading()) {
        @for (_ of [1, 2, 3]; track $index) { <div class="ur-skel" style="height: 110px"></div> }
      } @else if (error()) {
        <div class="ur-card"><app-unavailable title="Your reviews are unavailable" service="reputation" [error]="error()" (retry)="reload()" /></div>
      } @else if (total() === 0) {
        <div class="ur-card"><app-empty icon="edit_note" title="No reviews yet" message="After an experience, share how it went. Your review helps guides and travelers.">
          <a mat-flat-button routerLink="/app/account/traveler/to-review">Find experiences to review</a></app-empty></div>
      } @else {
        <div class="list ur-stagger">
          @for (r of rows(); track r.id) {
            <article class="ur-card ur-lift review">
              <div class="score"><b>{{ r.rating }}</b><span>/5</span></div>
              <div class="body">
                <div class="top"><app-star-rating [value]="r.rating" /><span class="ur-muted">{{ r.createdAt | date: 'd MMMM y' }}</span>
                  @if (r.hidden) { <app-status-chip value="HIDDEN" label="Hidden by a moderator" tone="warning" /> }</div>
                <p [class.none]="!r.comment">{{ r.comment || 'No comment left.' }}</p>
                @if (r.guideReply) { <p class="reply"><b>Reply from the guide:</b> {{ r.guideReply }}</p> }
              </div>
              @if (!r.hidden) { <button mat-icon-button class="del" (click)="remove(r)" aria-label="Delete review"><mat-icon>delete_outline</mat-icon></button> }
            </article>
          }
        </div>
        <mat-paginator class="ur-card" [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
      }
    </div>
  `,
  styles: `
    .list { display: flex; flex-direction: column; gap: 12px; }
    .review { display: flex; gap: 18px; align-items: flex-start; padding: 18px 20px; }
    .score { width: 56px; height: 56px; border-radius: 16px; display: flex; align-items: baseline; justify-content: center; padding-top: 12px;
      box-sizing: border-box; background: #fff8e6; color: #b76e00; flex-shrink: 0; }
    .score b { font-size: 22px; } .score span { font-size: 12px; opacity: .7; }
    .body { flex: 1; min-width: 0; }
    .top { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
    p { margin: 6px 0 0; color: #344054; line-height: 1.55; } p.none { color: #98a2b3; font-style: italic; }
    p.reply { padding: 10px 14px; border-radius: 12px; background: #f8f9fb; }
    .del { color: #98a2b3; } .del:hover { color: #e02d55; }
  `,
})
export class MyReviewsPage implements OnInit {
  private readonly api = inject(ReviewsApi);
  private readonly store = inject(CurrentUserStore);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  protected readonly rows = signal<Review[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly loading = signal(true);
  protected readonly error = signal<unknown>(null);
  protected size = 10;

  ngOnInit(): void { this.load(); }

  load(): void {
    this.api.search({ authorId: this.store.id(), includeHidden: true, page: this.page(), size: this.size }).subscribe({
      next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.error.set(null); this.loading.set(false); },
      error: (e) => { this.error.set(e); this.loading.set(false); },
    });
  }

  reload(): void { this.loading.set(true); this.load(); }
  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  async remove(r: Review): Promise<void> {
    if (!(await this.confirm.ask({ title: 'Delete this review?', message: 'The guide\'s rating will be updated.', confirmLabel: 'Delete', danger: true }))) return;
    this.api.delete(r.id).subscribe(() => { this.toast.success('Review deleted'); this.load(); });
  }
}
