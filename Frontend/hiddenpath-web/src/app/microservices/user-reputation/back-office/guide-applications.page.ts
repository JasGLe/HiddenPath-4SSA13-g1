import { Component, inject, input, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatTabsModule } from '@angular/material/tabs';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatDialog } from '@angular/material/dialog';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { EmptyState } from '@shared/ui/empty-state';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { GuideApplication, GuideApplicationStatus } from '../data-access/models';
import { applicationStatusTone } from '../data-access/levels';
import { GuideDecisionDialog } from './guide-decision-dialog';

const TABS: GuideApplicationStatus[] = ['PENDING', 'APPROVED', 'REJECTED'];

/** GET /api/guide-applications?status= (admin); approve/reject in a dialog. */
@Component({
  selector: 'app-guide-applications-admin',
  imports: [DatePipe, RouterLink, MatTabsModule, MatCardModule, MatButtonModule, MatPaginatorModule, PageHeader, StatusChip, EmptyState],
  template: `
    <div class="page">
      <app-page-header title="Guide applications" subtitle="Approving gives the guide role in Keycloak and notifies the user" />
      <mat-tab-group [selectedIndex]="tabIndex()" (selectedIndexChange)="selectTab($event)" mat-stretch-tabs="false">
        @for (t of tabs; track t) { <mat-tab [label]="t" /> }
      </mat-tab-group>
      @if (total() === 0) {
        <app-empty-state icon="badge" message="No applications with this status." />
      } @else {
        <div class="list">
          @for (a of rows(); track a.id) {
            <mat-card class="card">
              <div class="head">
                <div>
                  <a [routerLink]="['/admin/reputation/users', a.applicantId]" class="name">{{ a.applicantName }}</a>
                  <div class="muted">{{ a.applicantEmail }} · sent {{ a.createdAt | date: 'medium' }}</div>
                </div>
                <app-status-chip [value]="a.status" [tone]="tone(a.status)" />
              </div>
              <div class="muted">{{ a.city }} · {{ a.languages }}</div>
              <p>{{ a.motivation }}</p>
              @if (a.adminNote) { <p class="muted">Note: {{ a.adminNote }}</p> }
              @if (a.status === 'PENDING') {
                <div class="actions">
                  <button mat-stroked-button (click)="open(a, 'REJECTED')">Reject</button>
                  <button mat-flat-button (click)="open(a, 'APPROVED')">Approve</button>
                </div>
              }
            </mat-card>
          }
        </div>
        <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
      }
    </div>
  `,
  styles: `
    .list { display: flex; flex-direction: column; gap: 12px; }
    .card { padding: 16px 20px; display: flex; flex-direction: column; gap: 6px; }
    .head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
    .name { font-weight: 500; font-size: 16px; } p { margin: 4px 0; white-space: pre-line; }
    .actions { display: flex; justify-content: flex-end; gap: 8px; }
  `,
})
export class GuideApplicationsPage implements OnInit {
  readonly status = input<string>();
  private readonly api = inject(GuideApplicationsApi);
  private readonly dialog = inject(MatDialog);
  protected readonly tabs = TABS;
  protected readonly tone = applicationStatusTone;
  protected readonly tabIndex = signal(0);
  protected readonly rows = signal<GuideApplication[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected size = 20;

  ngOnInit(): void {
    this.tabIndex.set(Math.max(0, TABS.indexOf((this.status() ?? 'PENDING') as GuideApplicationStatus)));
    this.load();
  }

  load(): void {
    this.api.list({ status: TABS[this.tabIndex()], page: this.page(), size: this.size })
      .subscribe((p) => { this.rows.set(p.content); this.total.set(p.totalElements); });
  }

  selectTab(i: number): void { this.tabIndex.set(i); this.page.set(0); this.load(); }
  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  open(a: GuideApplication, decision: 'APPROVED' | 'REJECTED'): void {
    this.dialog.open(GuideDecisionDialog, { data: { application: a, decision } })
      .afterClosed().subscribe((changed) => { if (changed) this.load(); });
  }
}
