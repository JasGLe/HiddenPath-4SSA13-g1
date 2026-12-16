import { Component, inject, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { EmptyState } from '@shared/ui/empty-state';
import { PageHeader } from '@shared/ui/page-header';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Experience, ExperienceStatus } from '../data-access/models';
import { ALL_STATUSES } from '../data-access/status';
import { ExperienceStatusChip } from '../ui/experience-status';
import { RejectDialog } from '../ui/reject-dialog';

/** Moderation: list by status, publish or reject (with reason). */
@Component({
  selector: 'app-admin-experiences',
  imports: [
    CurrencyPipe, ReactiveFormsModule, RouterLink, MatTableModule, MatButtonModule, MatFormFieldModule, MatSelectModule,
    MatPaginatorModule, MatProgressSpinnerModule, PageHeader, EmptyState, ExperienceStatusChip,
  ],
  template: `
    <div class="page">
      <app-page-header title="Experiences moderation" subtitle="Review, publish or reject experiences" />
      <mat-form-field class="filter">
        <mat-label>Status</mat-label>
        <mat-select [formControl]="status" (selectionChange)="load(0)">
          <mat-option value="">All</mat-option>
          @for (s of statuses; track s) { <mat-option [value]="s">{{ s }}</mat-option> }
        </mat-select>
      </mat-form-field>

      @if (loading()) { <mat-spinner diameter="40" /> }
      @else if (items().length === 0) { <app-empty-state icon="fact_check" message="No experience for this filter." /> }
      @else {
        <table mat-table [dataSource]="items()">
          <ng-container matColumnDef="title">
            <th mat-header-cell *matHeaderCellDef>Title</th>
            <td mat-cell *matCellDef="let e"><a [routerLink]="['/app/experiences', e.id]">{{ e.title }}</a></td>
          </ng-container>
          <ng-container matColumnDef="city">
            <th mat-header-cell *matHeaderCellDef>City</th>
            <td mat-cell *matCellDef="let e">{{ e.city }}</td>
          </ng-container>
          <ng-container matColumnDef="price">
            <th mat-header-cell *matHeaderCellDef>Price</th>
            <td mat-cell *matCellDef="let e">{{ e.price | currency: 'EUR' }}</td>
          </ng-container>
          <ng-container matColumnDef="status">
            <th mat-header-cell *matHeaderCellDef>Status</th>
            <td mat-cell *matCellDef="let e"><app-experience-status [status]="e.status" /></td>
          </ng-container>
          <ng-container matColumnDef="actions">
            <th mat-header-cell *matHeaderCellDef></th>
            <td mat-cell *matCellDef="let e">
              @if (e.status !== 'PUBLISHED') { <button mat-button (click)="publish(e)">Publish</button> }
              @if (e.status !== 'REJECTED') { <button mat-button (click)="reject(e)">Reject</button> }
            </td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let row; columns: columns"></tr>
        </table>
        <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" hidePageSize (page)="onPage($event)" />
      }
    </div>
  `,
  styles: `.filter { margin-top: 16px; width: 240px; } table { width: 100%; }`,
})
export class AdminExperiencesPage implements OnInit {
  private readonly api = inject(ExperiencesApi);
  private readonly dialog = inject(MatDialog);
  private readonly toast = inject(ToastService);

  protected readonly statuses = ALL_STATUSES;
  protected readonly columns = ['title', 'city', 'price', 'status', 'actions'];
  protected readonly size = 15;
  protected readonly status = new FormControl<ExperienceStatus | ''>('PENDING_REVIEW', { nonNullable: true });
  protected readonly items = signal<Experience[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly loading = signal(true);

  ngOnInit(): void { this.load(0); }

  protected load(index: number): void {
    this.loading.set(true);
    this.api.search({ status: this.status.value, page: index, size: this.size, sort: 'title,asc' }).subscribe({
      next: (p) => { this.items.set(p.content); this.total.set(p.totalElements); this.page.set(index); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  protected onPage(e: PageEvent): void { this.load(e.pageIndex); }

  protected publish(e: Experience): void {
    this.api.publish(e.id).subscribe(() => { this.toast.success('Experience published'); this.load(this.page()); });
  }

  protected reject(e: Experience): void {
    this.dialog.open(RejectDialog, { data: { title: e.title }, width: '460px' }).afterClosed().subscribe((reason?: string) => {
      if (!reason) return;
      this.api.reject(e.id, reason).subscribe(() => { this.toast.success('Experience rejected'); this.load(this.page()); });
    });
  }
}