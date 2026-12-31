import { Component, inject, input, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { forkJoin, map } from 'rxjs';
import { MatButtonModule } from '@angular/material/button';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatDialog } from '@angular/material/dialog';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { GuideApplication, GuideApplicationStatus } from '../data-access/models';
import { applicationStatusTone, label } from '../data-access/levels';
import { Avatar } from '../ui/avatar';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';
import { GuideDecisionDialog } from './guide-decision-dialog';

const TABS: GuideApplicationStatus[] = ['PENDING', 'APPROVED', 'REJECTED'];

/** GET /api/guide-applications?status= (admin); approve/reject in a dialog. */
@Component({
  selector: 'app-guide-applications-admin',
  imports: [DatePipe, RouterLink, MatButtonToggleModule, MatIconModule, MatButtonModule, MatPaginatorModule, PageHeader, StatusChip, Avatar, EmptyIllustration, Unavailable],
  template: `
    <div class="ur-page">
      <app-page-header title="Guide applications" subtitle="Approving gives the guide role in Keycloak and notifies the user" />
      <mat-button-toggle-group class="ur-segmented tabs" hideSingleSelectionIndicator [value]="tabIndex()" (change)="selectTab($event.value)" aria-label="Application status">
        @for (t of tabs; track t; let i = $index) {
          <mat-button-toggle [value]="i">{{ pretty(t) }}<span class="ur-count">{{ counts()[t] ?? '·' }}</span></mat-button-toggle>
        }
      </mat-button-toggle-group>
      @if (loading()) {
        <div class="grid">@for (_ of [1, 2, 3]; track $index) { <div class="ur-skel" style="height: 230px"></div> }</div>
      } @else if (error()) {
        <div class="ur-card"><app-unavailable title="Guide applications unavailable" service="reputation" [error]="error()" (retry)="load()" /></div>
      } @else if (total() === 0) {
        <div class="ur-card"><app-empty icon="badge" [title]="tabIndex() === 0 ? 'No application waiting' : 'Nothing here'"
             message="New guide applications appear here as soon as travelers apply." /></div>
      } @else {
        <div class="grid ur-stagger">
          @for (a of rows(); track a.id) {
            <article class="ur-card ur-lift card">
              <header>
                <app-avatar [name]="a.applicantName" [size]="44" />
                <div class="who">
                  <a [routerLink]="['/admin/reputation/users', a.applicantId]" class="name">{{ a.applicantName }}</a>
                  <span class="ur-muted">{{ a.applicantEmail }}</span>
                </div>
                <app-status-chip [value]="a.status" [label]="pretty(a.status)" [tone]="tone(a.status)" />
              </header>
              <div class="tags">
                <span class="tag"><mat-icon>place</mat-icon>{{ a.city }}</span>
                <span class="tag"><mat-icon>translate</mat-icon>{{ a.languages }}</span>
                <span class="tag"><mat-icon>schedule</mat-icon>{{ a.createdAt | date: 'd MMM y' }}</span>
              </div>
              <blockquote>{{ a.motivation }}</blockquote>
              @if (a.adminNote) { <p class="note"><mat-icon>sticky_note_2</mat-icon>{{ a.adminNote }}</p> }
              @if (a.status === 'PENDING') {
                <footer>
                  <button mat-stroked-button (click)="open(a, 'REJECTED')"><mat-icon>close</mat-icon> Reject</button>
                  <button mat-flat-button (click)="open(a, 'APPROVED')"><mat-icon>check</mat-icon> Approve</button>
                </footer>
              }
            </article>
          }
        </div>
        <mat-paginator class="ur-card pag" [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
      }
    </div>
  `,
  styles: `
    .tabs { align-self: flex-start; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(340px, 1fr)); gap: 16px; }
    .card { padding: 20px; display: flex; flex-direction: column; gap: 14px; }
    header { display: flex; align-items: center; gap: 12px; }
    .who { display: flex; flex-direction: column; flex: 1; min-width: 0; }
    .name { font-weight: 600; font-size: 15px; color: #101828; text-decoration: none; }
    .name:hover { color: #2f6bff; }
    .tags { display: flex; flex-wrap: wrap; gap: 6px; }
    .tag { display: inline-flex; align-items: center; gap: 4px; padding: 4px 10px; border-radius: 999px; background: #f2f4f7; font-size: 12px; color: #475467; }
    .tag mat-icon { font-size: 15px; width: 15px; height: 15px; }
    blockquote { margin: 0; padding: 12px 14px; border-left: 3px solid #c8d6ff; border-radius: 4px 12px 12px 4px; background: #f8f9ff;
      color: #344054; line-height: 1.55; white-space: pre-line; font-size: 14px; }
    .note { display: flex; gap: 6px; margin: 0; font-size: 13px; color: #667085; }
    .note mat-icon { font-size: 16px; width: 16px; height: 16px; }
    footer { display: flex; justify-content: flex-end; gap: 8px; margin-top: auto; }
    .pag { padding: 0 8px; }
  `,
})
export class GuideApplicationsPage implements OnInit {
  readonly status = input<string>();
  private readonly api = inject(GuideApplicationsApi);
  private readonly dialog = inject(MatDialog);
  protected readonly tabs = TABS;
  protected readonly tone = applicationStatusTone;
  protected readonly pretty = label;
  protected readonly loading = signal(true);
  protected readonly error = signal<unknown>(null);
  protected readonly counts = signal<Partial<Record<GuideApplicationStatus, number>>>({});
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

  open(a: GuideApplication, decision: 'APPROVED' | 'REJECTED'): void {
    this.dialog.open(GuideDecisionDialog, { data: { application: a, decision }, panelClass: 'ur-dialog' })
      .afterClosed().subscribe((changed) => { if (changed) this.load(); });
  }
}
