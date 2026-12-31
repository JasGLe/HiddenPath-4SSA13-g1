import { Component, inject, input, OnInit, signal } from '@angular/core';
import { forkJoin, map } from 'rxjs';
import { DatePipe } from '@angular/common';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { ReportsApi } from '../data-access/reports.api';
import { Report, ReportStatus } from '../data-access/models';
import { label, reportStatusTone } from '../data-access/levels';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';
import { ReportDecisionDialog } from './report-decision-dialog';

const TABS: ReportStatus[] = ['PENDING', 'IN_REVIEW', 'RESOLVED', 'REJECTED'];

/** GET /api/reports?status= (admin), one tab per status. */
@Component({
  selector: 'app-reports-admin',
  imports: [DatePipe, MatButtonToggleModule, MatIconModule, MatTableModule, MatPaginatorModule, MatButtonModule, PageHeader, StatusChip, EmptyIllustration, Unavailable],
  template: `
    <div class="ur-page">
      <app-page-header title="Reports" subtitle="Reports sent by travelers and guides about users and reviews" />
      <mat-button-toggle-group class="ur-segmented tabs" hideSingleSelectionIndicator [value]="tabIndex()" (change)="selectTab($event.value)" aria-label="Report status">
        @for (t of tabs; track t; let i = $index) {
          <mat-button-toggle [value]="i">{{ pretty(t) }}<span class="ur-count">{{ counts()[t] ?? '·' }}</span></mat-button-toggle>
        }
      </mat-button-toggle-group>
      <div class="ur-card ur-table-card">
        @if (loading()) {
          <div class="skel">@for (_ of [1, 2, 3, 4]; track $index) { <div class="ur-skel" style="height: 44px"></div> }</div>
        } @else if (error()) {
          <app-unavailable title="Reports unavailable" service="reputation" [error]="error()" (retry)="load()" />
        } @else if (total() === 0) {
          <app-empty [icon]="tabIndex() === 0 ? 'task_alt' : 'flag'" [title]="tabIndex() === 0 ? 'All caught up' : 'Nothing here'"
                     [message]="tabIndex() === 0 ? 'No report is waiting for a decision.' : 'No report with this status.'" />
        } @else {
          <div class="ur-scroll">
            <table mat-table [dataSource]="rows()" class="ur-table">
              <ng-container matColumnDef="target"><th mat-header-cell *matHeaderCellDef>Target</th>
                <td mat-cell *matCellDef="let r"><span class="target">
                  <span class="ur-icon-tile sm" [class]="r.targetType === 'USER' ? 'ur-tone-orange' : 'ur-tone-violet'"><mat-icon>{{ r.targetType === 'USER' ? 'person' : 'rate_review' }}</mat-icon></span>
                  {{ r.targetType === 'USER' ? 'User' : 'Review' }}</span></td></ng-container>
              <ng-container matColumnDef="reason"><th mat-header-cell *matHeaderCellDef>Reason</th>
                <td mat-cell *matCellDef="let r"><b class="reason">{{ r.reason }}</b>@if (r.description) {<div class="ur-muted desc">{{ r.description }}</div>}</td></ng-container>
              <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Sent</th><td mat-cell *matCellDef="let r" class="ur-muted">{{ r.createdAt | date: 'd MMM y, HH:mm' }}</td></ng-container>
              <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Status</th><td mat-cell *matCellDef="let r"><app-status-chip [value]="r.status" [label]="pretty(r.status)" [tone]="tone(r.status)" /></td></ng-container>
              <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th><td mat-cell *matCellDef="let r"><button mat-stroked-button (click)="open(r); $event.stopPropagation()">Open</button></td></ng-container>
              <tr mat-header-row *matHeaderRowDef="cols"></tr>
              <tr mat-row *matRowDef="let row; columns: cols" class="ur-click" (click)="open(row)"></tr>
            </table>
          </div>
          <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
        }
      </div>
    </div>
  `,
  styles: `
    .tabs { align-self: flex-start; }
    .skel { display: flex; flex-direction: column; gap: 12px; padding: 20px; }
    .target { display: inline-flex; align-items: center; gap: 10px; font-weight: 500; }
    .sm { width: 32px; height: 32px; border-radius: 10px; } .sm mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .reason { font-weight: 600; color: #101828; }
    .desc { max-width: 380px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  `,
})
export class ReportsPage implements OnInit {
  /** ?status= from the overview tiles */
  readonly status = input<string>();
  private readonly api = inject(ReportsApi);
  private readonly dialog = inject(MatDialog);
  protected readonly tabs = TABS;
  protected readonly cols = ['target', 'reason', 'date', 'status', 'actions'];
  protected readonly pretty = label;
  protected readonly loading = signal(true);
  protected readonly error = signal<unknown>(null);
  protected readonly counts = signal<Partial<Record<ReportStatus, number>>>({});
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
    this.loading.set(true);
    this.error.set(null);
    this.api.list({ status: TABS[this.tabIndex()], page: this.page(), size: this.size }).subscribe({
      next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.loading.set(false); },
      error: (e) => { this.error.set(e); this.loading.set(false); },
    });
    forkJoin(Object.fromEntries(TABS.map((t) => [t, this.api.list({ status: t, size: 1 }).pipe(map((p) => p.totalElements))])))
      .subscribe({ next: (c) => this.counts.set(c), error: () => undefined }); // the list above says it
  }

  selectTab(i: number): void { this.tabIndex.set(i); this.page.set(0); this.load(); }
  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  open(r: Report): void {
    this.dialog.open(ReportDecisionDialog, { data: r, panelClass: 'ur-dialog' }).afterClosed().subscribe((changed) => { if (changed) this.load(); });
  }
}
