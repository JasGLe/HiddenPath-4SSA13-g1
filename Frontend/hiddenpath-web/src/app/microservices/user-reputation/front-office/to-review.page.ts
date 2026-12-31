import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { PageHeader } from '@shared/ui/page-header';
import { UsersApi } from '../data-access/users.api';
import { ReviewableExperience } from '../data-access/models';
import { ReviewDialog } from '../ui/review-dialog';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';

const COVERS = [
  'linear-gradient(135deg, #6d9bff, #7a4cf0)', 'linear-gradient(135deg, #ffb35c, #ff6a88)',
  'linear-gradient(135deg, #34d399, #0ea5a4)', 'linear-gradient(135deg, #a78bfa, #ec4899)',
];

/** GET /api/users/me/reviewable-experiences -> review dialog -> POST /api/reviews */
@Component({
  selector: 'app-to-review',
  imports: [DatePipe, MatIconModule, MatButtonModule, PageHeader, EmptyIllustration, Unavailable],
  template: `
    <div class="ur-page">
      <app-page-header title="Experiences to review" subtitle="Completed, still published, and not reviewed yet" />
      @if (loading()) {
        <div class="grid">@for (_ of [1, 2, 3]; track $index) { <div class="ur-skel" style="height: 240px"></div> }</div>
      } @else if (error()) {
        <div class="ur-card"><app-unavailable title="Experiences to review unavailable" service="reputation" needs="booking" [error]="error()" (retry)="ngOnInit()" /></div>
      } @else if (items().length === 0) {
        <div class="ur-card"><app-empty icon="celebration" title="You're all caught up"
          message="Nothing left to review. Thanks for helping other travelers find great guides!" /></div>
      } @else {
        <div class="grid ur-stagger">
          @for (e of items(); track e.bookingId; let i = $index) {
            <article class="ur-card ur-lift card">
              <div class="cover" [style.background]="cover(i)">
                <span class="city"><mat-icon>place</mat-icon>{{ e.city }}</span>
                <span class="initial">{{ e.city.charAt(0) }}</span>
              </div>
              <div class="body">
                <h3>{{ e.title }}</h3>
                <span class="ur-muted"><mat-icon>event_available</mat-icon> Booked {{ e.bookingDate | date: 'd MMM y' }}</span>
                <button mat-flat-button (click)="review(e)"><mat-icon>star</mat-icon> Write a review</button>
              </div>
            </article>
          }
        </div>
      }
    </div>
  `,
  styles: `
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 18px; }
    .card { overflow: hidden; display: flex; flex-direction: column; }
    .cover { position: relative; height: 120px; display: flex; align-items: flex-end; padding: 12px; box-sizing: border-box; }
    .initial { position: absolute; right: 14px; top: -6px; font-size: 96px; font-weight: 800; color: rgba(255, 255, 255, .35); line-height: 1; }
    .city { display: inline-flex; align-items: center; gap: 4px; padding: 4px 10px 4px 6px; border-radius: 999px; font-size: 12px; font-weight: 600;
      background: rgba(255, 255, 255, .9); color: #344054; backdrop-filter: blur(6px); position: relative; }
    .city mat-icon { font-size: 16px; width: 16px; height: 16px; }
    .body { padding: 16px 18px 18px; display: flex; flex-direction: column; gap: 8px; flex: 1; }
    h3 { margin: 0; font-size: 16px; font-weight: 600; color: #101828; }
    .ur-muted { display: inline-flex; align-items: center; gap: 4px; }
    .ur-muted mat-icon { font-size: 16px; width: 16px; height: 16px; }
    button { margin-top: auto; align-self: flex-start; }
  `,
})
export class ToReviewPage implements OnInit {
  private readonly api = inject(UsersApi);
  private readonly dialog = inject(MatDialog);
  protected readonly items = signal<ReviewableExperience[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<unknown>(null);

  ngOnInit(): void {
    this.loading.set(true);
    this.error.set(null);
    this.api.reviewableExperiences().subscribe({
      next: (list) => { this.items.set(list); this.loading.set(false); },
      error: (e) => { this.error.set(e); this.loading.set(false); },
    });
  }

  protected cover(i: number): string { return COVERS[i % COVERS.length]; }

  review(e: ReviewableExperience): void {
    this.dialog.open(ReviewDialog, { data: e, panelClass: 'ur-dialog' }).afterClosed().subscribe((created) => {
      if (created) this.items.update((list) => list.filter((x) => x.bookingId !== e.bookingId));
    });
  }
}
