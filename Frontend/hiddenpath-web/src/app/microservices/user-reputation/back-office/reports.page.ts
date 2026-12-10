import { Component, inject, input, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatTabsModule } from '@angular/material/tabs';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog } from '@angular/material/dialog';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { EmptyState } from '@shared/ui/empty-state';
import { ReportsApi } from '../data-access/reports.api';
import { Report, ReportStatus } from '../data-access/models';
import { reportStatusTone } from '../data-access/levels';
import { ReportDecisionDialog } from './report-decision-dialog';

const TABS: ReportStatus[] = ['PENDING', 'IN_REVIEW', 'RESOLVED', 'REJECTED'];

/** GET /api/reports?status= (admin), one tab per status. */
@Component({
  selector: 'app-reports-admin',
  imports: [DatePipe, MatTabsModule, MatTableModule, MatPaginatorModule, MatButtonModule, MatCardModule, PageHeader, StatusChip, EmptyState],
  template: `
    <div class="page">
      <app-page-header title="Reports" subtitle="Reports sent by travelers and guides about users and reviews" />
      <mat-tab-group [selectedIndex]="tabIndex()" (selectedIndexChange)="selectTab($event)" mat-stretch-tabs="false">
        @for (t of tabs; track t) { <mat-tab [label]="t.replace('_', ' ')" /> }
      </mat-tab-group>
      @if (total() === 0) {
        <app-empty-state icon="flag" message="No reports with this status." />
      } @else {
        <mat-card class="table-box">
          <table mat-table [dataSource]="rows()" class="full">
            <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'short' }}</td></ng-container>
            <ng-container matColumnDef="target"><th mat-header-cell *matHeaderCellDef>Target</th><td mat-cell *matCellDef="let r">{{ r.targetType }}</td></ng-container>
            <ng-container matColumnDef="reason"><th mat-header-cell *matHeaderCellDef>Reason</th><td mat-cell *matCellDef="let r">{{ r.reason }}</td></ng-container>
            <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Status</th><td mat-cell *matCellDef="let r"><app-status-chip [value]="r.status" [tone]="tone(r.status)" /></td></ng-container>
            <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th><td mat-cell *matCellDef="let r"><button mat-stroked-button (click)="open(r)">Open</button></td></ng-container>
            <tr mat-header-row *matHeaderRowDef="cols"></tr>
            <tr mat-row *matRowDef="let row; columns: cols"></tr>
          </table>
          <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
        </mat-card>
      }
    </div>
  `,
  styles: `mat-card { border-radius: 16px; }`,
})
export class ReportsPage implements OnInit {
  /** ?status= from the overview tiles */
  readonly status = input<string>();
  private readonly api = inject(ReportsApi);
  private readonly dialog = inject(MatDialog);
  protected readonly tabs = TABS;
  protected readonly cols = ['date', 'target', 'reason', 'status', 'actions'];
  protected readonly tone = reportStatusTone;
  protected readonly tabIndex = signal(0);
  protected readonly rows = signal<Report[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected size = 20;

  ngOnInit(): void {
    this.tabIndex.set(Math.max(0, TABS.indexOf((this.status() ?? 'PENDING') as ReportStatus)));
    this.load();
  }

  load(): void {
    this.api.list({ status: TABS[this.tabIndex()], page: this.page(), size: this.size })
      .subscribe((p) => { this.rows.set(p.content); this.total.set(p.totalElements); });
  }

  selectTab(i: number): void { this.tabIndex.set(i); this.page.set(0); this.load(); }
  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  open(r: Report): void {
    this.dialog.open(ReportDecisionDialog, { data: r }).afterClosed().subscribe((changed) => { if (changed) this.load(); });
  }
}
