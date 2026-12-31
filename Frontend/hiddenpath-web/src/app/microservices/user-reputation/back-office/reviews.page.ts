import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { PageHeader } from '@shared/ui/page-header';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { StatusChip } from '@shared/ui/status-chip';
import { ToastService } from '@shared/ui/toast.service';
import { ReviewsApi } from '../data-access/reviews.api';
import { Review } from '../data-access/models';
import { StarRating } from '../ui/star-rating';
import { Avatar } from '../ui/avatar';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** GET /api/reviews?guideId=&experienceId= · DELETE /api/reviews/{id} (admin) */
@Component({
  selector: 'app-reviews-admin',
  imports: [DatePipe, RouterLink, FormsModule, MatTableModule, MatPaginatorModule, MatButtonModule, MatFormFieldModule,
    MatInputModule, MatIconModule, PageHeader, StatusChip, StarRating, Avatar, EmptyIllustration, Unavailable],
  template: `
    <div class="ur-page">
      <app-page-header title="Reviews" [subtitle]="loading() ? 'Loading…' : error() ? '' : total() + ' review' + (total() === 1 ? '' : 's')" />
      <form class="ur-card filters" (ngSubmit)="apply()">
        <mat-icon class="fi">filter_list</mat-icon>
        <mat-form-field appearance="outline" subscriptSizing="dynamic"><mat-label>Guide id</mat-label><input matInput name="guide" [(ngModel)]="guideId" placeholder="UUID"></mat-form-field>
        <mat-form-field appearance="outline" subscriptSizing="dynamic"><mat-label>Experience id</mat-label><input matInput name="exp" [(ngModel)]="experienceId" placeholder="UUID"></mat-form-field>
        <button mat-flat-button type="submit">Apply</button>
        <button mat-button type="button" (click)="clear()">Clear</button>
        @if (invalid()) { <span class="error"><mat-icon>error</mat-icon> Ids must be UUIDs.</span> }
      </form>
      <div class="ur-card ur-table-card">
        @if (loading()) {
          <div class="skel">@for (_ of [1, 2, 3, 4]; track $index) { <div class="ur-skel" style="height: 44px"></div> }</div>
        } @else if (error()) {
          <app-unavailable title="Reviews unavailable" service="reputation" [error]="error()" (retry)="reload()" />
        } @else if (total() === 0) {
          <app-empty icon="reviews" title="No reviews" message="No review matches these filters." />
        } @else {
          <div class="ur-scroll">
            <table mat-table [dataSource]="rows()" class="ur-table">
              <ng-container matColumnDef="author"><th mat-header-cell *matHeaderCellDef>Author</th>
                <td mat-cell *matCellDef="let r"><a class="who" [routerLink]="['/admin/reputation/users', r.authorId]">
                  <app-avatar [name]="r.authorName" [size]="32" />{{ r.authorName }}</a></td></ng-container>
              <ng-container matColumnDef="rating"><th mat-header-cell *matHeaderCellDef>Rating</th><td mat-cell *matCellDef="let r"><app-star-rating [value]="r.rating" /></td></ng-container>
              <ng-container matColumnDef="comment"><th mat-header-cell *matHeaderCellDef>Comment</th><td mat-cell *matCellDef="let r" class="comment">@if (r.hidden) {<app-status-chip value="HIDDEN" label="Hidden" tone="neutral" /> }{{ r.comment || '–' }}</td></ng-container>
              <ng-container matColumnDef="guide"><th mat-header-cell *matHeaderCellDef>Guide</th>
                <td mat-cell *matCellDef="let r"><a mat-button [routerLink]="['/admin/reputation/users', r.guideId]">View guide</a></td></ng-container>
              <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r" class="ur-muted">{{ r.createdAt | date: 'd MMM y' }}</td></ng-container>
              <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
                <td mat-cell *matCellDef="let r"><button mat-icon-button class="ur-danger-text del" (click)="remove(r)" aria-label="Delete review"><mat-icon>delete_outline</mat-icon></button></td></ng-container>
              <tr mat-header-row *matHeaderRowDef="cols"></tr>
              <tr mat-row *matRowDef="let row; columns: cols"></tr>
            </table>
          </div>
          <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
        }
      </div>
    </div>
  `,
  styles: `
    .filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; padding: 14px 18px; }
    .skel { display: flex; flex-direction: column; gap: 12px; padding: 20px; }
    .fi { color: #98a2b3; }
    .error { display: inline-flex; align-items: center; gap: 4px; color: #e02d55; font-size: 13px; }
    .error mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .who { display: inline-flex; align-items: center; gap: 10px; text-decoration: none; color: #101828; font-weight: 500; }
    .comment { max-width: 420px; color: #344054; }
    .del { color: #e02d55; }
  `,
})
export class ReviewsPage implements OnInit {
  private readonly api = inject(ReviewsApi);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  protected readonly cols = ['author', 'rating', 'comment', 'guide', 'date', 'actions'];
  protected readonly rows = signal<Review[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly loading = signal(true);
  protected readonly error = signal<unknown>(null);
  protected readonly invalid = signal(false);
  protected guideId = '';
  protected experienceId = '';
  protected size = 20;

  ngOnInit(): void { this.load(); }

  apply(): void {
    const ids = [this.guideId.trim(), this.experienceId.trim()].filter(Boolean);
    this.invalid.set(ids.some((i) => !UUID.test(i)));
    if (!this.invalid()) { this.page.set(0); this.load(); }
  }

  clear(): void { this.guideId = ''; this.experienceId = ''; this.invalid.set(false); this.page.set(0); this.load(); }

  load(): void {
    this.api.search({ guideId: this.guideId.trim() || null, experienceId: this.experienceId.trim() || null, includeHidden: true, page: this.page(), size: this.size })
      .subscribe({
        next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.error.set(null); this.loading.set(false); },
        error: (e) => { this.error.set(e); this.loading.set(false); },
      });
  }

  reload(): void { this.loading.set(true); this.load(); }
  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  async remove(r: Review): Promise<void> {
    if (!(await this.confirm.ask({ title: 'Delete this review?', message: `${r.rating}★ by ${r.authorName}. The guide's reputation is recomputed.`, confirmLabel: 'Delete', danger: true }))) return;
    this.api.delete(r.id).subscribe(() => { this.toast.success('Review deleted'); this.load(); });
  }
}
