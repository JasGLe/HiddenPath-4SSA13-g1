import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { PageHeader } from '@shared/ui/page-header';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { ToastService } from '@shared/ui/toast.service';
import { ReviewsApi } from '../data-access/reviews.api';
import { Review } from '../data-access/models';
import { StarRating } from '../ui/star-rating';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** GET /api/reviews?guideId=&experienceId= · DELETE /api/reviews/{id} (admin) */
@Component({
  selector: 'app-reviews-admin',
  imports: [DatePipe, RouterLink, FormsModule, MatTableModule, MatPaginatorModule, MatButtonModule, MatCardModule, MatFormFieldModule,
    MatInputModule, PageHeader, StarRating],
  template: `
    <div class="page">
      <app-page-header title="Reviews" [subtitle]="total() + ' review(s)'" />
      <form class="filters" (ngSubmit)="apply()">
        <mat-form-field appearance="outline" subscriptSizing="dynamic"><mat-label>Guide id</mat-label><input matInput name="guide" [(ngModel)]="guideId" placeholder="UUID"></mat-form-field>
        <mat-form-field appearance="outline" subscriptSizing="dynamic"><mat-label>Experience id</mat-label><input matInput name="exp" [(ngModel)]="experienceId" placeholder="UUID"></mat-form-field>
        <button mat-stroked-button type="submit">Filter</button>
        <button mat-button type="button" (click)="clear()">Clear</button>
      </form>
      @if (invalid()) { <p class="error">Ids must be UUIDs.</p> }
      <mat-card class="table-box">
        <table mat-table [dataSource]="rows()" class="full">
          <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'mediumDate' }}</td></ng-container>
          <ng-container matColumnDef="author"><th mat-header-cell *matHeaderCellDef>Author</th>
            <td mat-cell *matCellDef="let r"><a [routerLink]="['/admin/reputation/users', r.authorId]">{{ r.authorName }}</a></td></ng-container>
          <ng-container matColumnDef="guide"><th mat-header-cell *matHeaderCellDef>Guide</th>
            <td mat-cell *matCellDef="let r"><a [routerLink]="['/admin/reputation/users', r.guideId]">profile</a></td></ng-container>
          <ng-container matColumnDef="rating"><th mat-header-cell *matHeaderCellDef>Rating</th><td mat-cell *matCellDef="let r"><app-star-rating [value]="r.rating" /></td></ng-container>
          <ng-container matColumnDef="comment"><th mat-header-cell *matHeaderCellDef>Comment</th><td mat-cell *matCellDef="let r">{{ r.comment || '–' }}</td></ng-container>
          <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th><td mat-cell *matCellDef="let r"><button mat-button class="danger" (click)="remove(r)">Delete</button></td></ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols"></tr>
        </table>
        <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
      </mat-card>
    </div>
  `,
  styles: `.filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; } .error { color: var(--mat-sys-error); margin: 0; } .danger { color: var(--mat-sys-error); } mat-card { border-radius: 16px; }`,
})
export class ReviewsPage implements OnInit {
  private readonly api = inject(ReviewsApi);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);
  protected readonly cols = ['date', 'author', 'guide', 'rating', 'comment', 'actions'];
  protected readonly rows = signal<Review[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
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
    this.api.search({ guideId: this.guideId.trim() || null, experienceId: this.experienceId.trim() || null, page: this.page(), size: this.size })
      .subscribe((p) => { this.rows.set(p.content); this.total.set(p.totalElements); });
  }

  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  async remove(r: Review): Promise<void> {
    if (!(await this.confirm.ask({ title: 'Delete this review?', message: `${r.rating}★ by ${r.authorName}. The guide's reputation is recomputed.`, confirmLabel: 'Delete', danger: true }))) return;
    this.api.delete(r.id).subscribe(() => { this.toast.success('Review deleted'); this.load(); });
  }
}
