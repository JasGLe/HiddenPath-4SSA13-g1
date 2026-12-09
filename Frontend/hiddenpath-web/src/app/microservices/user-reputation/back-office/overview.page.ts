import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { forkJoin, map } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { UsersApi } from '../data-access/users.api';
import { ReportsApi } from '../data-access/reports.api';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { Report } from '../data-access/models';
import { reportStatusTone } from '../data-access/levels';

/** Counters use size=1 and read totalElements. */
@Component({
  selector: 'app-reputation-overview',
  imports: [DatePipe, RouterLink, MatCardModule, MatTableModule, MatButtonModule, PageHeader, StatusChip],
  template: `
    <div class="page">
      <app-page-header title="Users & reputation" subtitle="Moderation overview" />
      <div class="tiles">
        <a mat-card class="tile" routerLink="reports" [queryParams]="{ status: 'PENDING' }"><div class="muted">Pending reports</div><div class="num warn">{{ c().pending }}</div></a>
        <a mat-card class="tile" routerLink="reports" [queryParams]="{ status: 'IN_REVIEW' }"><div class="muted">In review</div><div class="num">{{ c().inReview }}</div></a>
        <a mat-card class="tile" routerLink="guide-applications"><div class="muted">Guide applications</div><div class="num warn">{{ c().applications }}</div></a>
        <a mat-card class="tile" routerLink="users" [queryParams]="{ status: 'SUSPENDED' }"><div class="muted">Suspended users</div><div class="num">{{ c().suspended }}</div></a>
        <a mat-card class="tile" routerLink="users" [queryParams]="{ status: 'BANNED' }"><div class="muted">Banned users</div><div class="num">{{ c().banned }}</div></a>
      </div>
      <mat-card>
        <h2 class="title">Latest pending reports</h2>
        <div class="table-box">
          <table mat-table [dataSource]="latest()" class="full">
            <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>Date</th><td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'short' }}</td></ng-container>
            <ng-container matColumnDef="target"><th mat-header-cell *matHeaderCellDef>Target</th><td mat-cell *matCellDef="let r">{{ r.targetType }}</td></ng-container>
            <ng-container matColumnDef="reason"><th mat-header-cell *matHeaderCellDef>Reason</th><td mat-cell *matCellDef="let r">{{ r.reason }}</td></ng-container>
            <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Status</th><td mat-cell *matCellDef="let r"><app-status-chip [value]="r.status" [tone]="tone(r.status)" /></td></ng-container>
            <tr mat-header-row *matHeaderRowDef="cols"></tr>
            <tr mat-row *matRowDef="let row; columns: cols"></tr>
          </table>
        </div>
        <div class="more"><a mat-button routerLink="reports">All reports</a></div>
      </mat-card>
    </div>
  `,
  styles: `
    .tiles { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 16px; }
    .tile { padding: 16px; text-decoration: none; color: inherit; } .num { font-size: 30px; font-weight: 700; } .warn { color: var(--mat-sys-tertiary); }
    .title { font-size: 16px; margin: 16px; } .more { display: flex; justify-content: flex-end; padding: 8px; }
  `,
})
export class OverviewPage implements OnInit {
  private readonly users = inject(UsersApi);
  private readonly reports = inject(ReportsApi);
  private readonly applications = inject(GuideApplicationsApi);
  protected readonly cols = ['date', 'target', 'reason', 'status'];
  protected readonly tone = reportStatusTone;
  protected readonly c = signal({ pending: 0, inReview: 0, applications: 0, suspended: 0, banned: 0 });
  protected readonly latest = signal<Report[]>([]);

  ngOnInit(): void {
    const total = map((p: { totalElements: number }) => p.totalElements);
    forkJoin({
      pending: this.reports.list({ status: 'PENDING', size: 1 }).pipe(total),
      inReview: this.reports.list({ status: 'IN_REVIEW', size: 1 }).pipe(total),
      applications: this.applications.list({ status: 'PENDING', size: 1 }).pipe(total),
      suspended: this.users.list({ status: 'SUSPENDED', size: 1 }).pipe(total),
      banned: this.users.list({ status: 'BANNED', size: 1 }).pipe(total),
    }).subscribe((c) => this.c.set(c));
    this.reports.list({ status: 'PENDING', size: 5 }).subscribe((p) => this.latest.set(p.content));
  }
}
