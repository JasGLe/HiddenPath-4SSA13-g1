import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { ToastService } from '@shared/ui/toast.service';
import { CurrentUserStore } from '../data-access/current-user.store';
import { ReviewsApi } from '../data-access/reviews.api';
import { Review } from '../data-access/models';
import { StarRating } from './star-rating';
import { ReportDialog } from './report-dialog';
import { Avatar } from './avatar';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';

/** Paginated reviews about one guide (GET /api/reviews?guideId=), with a Report button per review; the guide can also reply. */
@Component({
  selector: 'app-guide-reviews-table',
  imports: [DatePipe, FormsModule, MatFormFieldModule, MatInputModule, MatIconModule, MatPaginatorModule, MatButtonModule, StarRating, Avatar, EmptyIllustration, Unavailable],
  template: `
    @if (loading()) {
      @for (_ of [1, 2, 3]; track $index) { <div class="ur-skel" style="height: 96px; margin-bottom: 12px"></div> }
    } @else if (error()) {
      <app-unavailable title="Reviews unavailable" service="reputation" [error]="error()" (retry)="reload()" />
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
              @if (details(r); as d) { <div class="ur-muted det">{{ d }}</div> }
              @if (editing() === r.id) {
                <mat-form-field appearance="outline" class="field" subscriptSizing="dynamic">
                  <mat-label>Your public reply</mat-label>
                  <textarea matInput rows="3" maxlength="1000" [(ngModel)]="text"></textarea>
                </mat-form-field>
                <div class="acts">
                  <button mat-flat-button (click)="send(r)" [disabled]="busy() || !text.trim()">Publish reply</button>
                  <button mat-button (click)="editing.set(null)">Cancel</button>
                </div>
              } @else if (r.guideReply) {
                <div class="reply">
                  <div class="top"><b>{{ mine() ? 'Your reply' : 'Reply from the guide' }}</b>
                    <span class="ur-muted">{{ r.guideRepliedAt | date: 'd MMM y' }}</span></div>
                  <p>{{ r.guideReply }}</p>
                  @if (mine()) {
                    <div class="acts"><button mat-button (click)="edit(r)">Edit</button><button mat-button (click)="removeReply(r)">Delete</button></div>
                  }
                </div>
              } @else if (mine()) {
                <button mat-button class="answer" (click)="edit(r)"><mat-icon>reply</mat-icon> Reply</button>
              }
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
    .det { margin-top: 4px; font-size: 13px; }
    .field { width: 100%; margin-top: 10px; }
    .acts { display: flex; gap: 8px; margin-top: 8px; }
    .answer { margin: 6px 0 0 -8px; }
    .reply { margin-top: 10px; padding: 12px 14px; border-radius: 12px; background: #f8f9fb; border-left: 3px solid #c8d6ff; }
    mat-paginator { background: transparent; }
  `,
})
export class GuideReviewsTable {
  readonly guideId = input.required<string>();
  private readonly api = inject(ReviewsApi);
  private readonly dialog = inject(MatDialog);
  private readonly store = inject(CurrentUserStore);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  /** The guide is looking at their own reviews. */
  protected readonly mine = computed(() => this.store.id() === this.guideId());
  protected readonly editing = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected text = '';
  protected readonly loading = signal(true);
  protected readonly rows = signal<Review[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly error = signal<unknown>(null);
  protected size = 10;

  constructor() {
    effect(() => { this.guideId(); untracked(() => { this.page.set(0); this.load(); }); });
  }

  load(): void {
    this.api.search({ guideId: this.guideId(), page: this.page(), size: this.size })
      .subscribe({
        next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.error.set(null); this.loading.set(false); },
        error: (e) => { this.error.set(e); this.loading.set(false); },
      });
  }

  reload(): void { this.loading.set(true); this.load(); }
  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  protected details(r: Review): string {
    return [['Communication', r.communicationRating], ['Safety', r.safetyRating], ['Authenticity', r.authenticityRating]]
      .filter(([, v]) => v).map(([k, v]) => `${k} ${v}/5`).join(' · ');
  }

  edit(r: Review): void { this.text = r.guideReply ?? ''; this.editing.set(r.id); }

  send(r: Review): void {
    this.busy.set(true);
    this.api.reply(r.id, this.text.trim()).subscribe({
      next: () => { this.busy.set(false); this.editing.set(null); this.toast.success('Reply published'); this.load(); },
      error: () => this.busy.set(false),
    });
  }

  async removeReply(r: Review): Promise<void> {
    if (!(await this.confirm.ask({ title: 'Delete your reply?', message: 'Travelers will no longer see it.', confirmLabel: 'Delete', danger: true }))) return;
    this.api.deleteReply(r.id).subscribe(() => { this.toast.success('Reply deleted'); this.load(); });
  }

  report(r: Review): void {
    const subject = `${r.rating}★ by ${r.authorName}: "${(r.comment ?? '').slice(0, 80)}"`;
    this.dialog.open(ReportDialog, { data: { targetType: 'REVIEW', targetId: r.id, subject }, panelClass: 'ur-dialog' });
  }
}
