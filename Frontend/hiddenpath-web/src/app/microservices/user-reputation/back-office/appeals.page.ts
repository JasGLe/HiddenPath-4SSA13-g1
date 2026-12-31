import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { ToastService } from '@shared/ui/toast.service';
import { AppealsApi } from '../data-access/appeals.api';
import { Appeal, AppealStatus } from '../data-access/models';
import { applicationStatusTone, label } from '../data-access/levels';
import { Avatar } from '../ui/avatar';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';

const TABS: AppealStatus[] = ['PENDING', 'ACCEPTED', 'REJECTED'];

/** GET /api/suspension-appeals?status= (admin); accept or reject with a note, on the card itself. */
@Component({
  selector: 'app-appeals-admin',
  imports: [DatePipe, FormsModule, RouterLink, MatButtonModule, MatButtonToggleModule, MatFormFieldModule, MatIconModule, MatInputModule,
    MatPaginatorModule, PageHeader, StatusChip, Avatar, EmptyIllustration, Unavailable],
  template: `
    <div class="ur-page">
      <app-page-header title="Suspension appeals" subtitle="Accepting reactivates the account and notifies the user" />
      <mat-button-toggle-group class="ur-segmented tabs" hideSingleSelectionIndicator [value]="tab()" (change)="selectTab($event.value)" aria-label="Appeal status">
        @for (t of tabs; track t) { <mat-button-toggle [value]="t">{{ pretty(t) }}</mat-button-toggle> }
      </mat-button-toggle-group>
      @if (loading()) {
        <div class="grid">@for (_ of [1, 2, 3]; track $index) { <div class="ur-skel" style="height: 230px"></div> }</div>
      } @else if (error()) {
        <div class="ur-card"><app-unavailable title="Suspension appeals unavailable" service="reputation" [error]="error()" (retry)="load()" /></div>
      } @else if (total() === 0) {
        <div class="ur-card"><app-empty icon="gavel" [title]="tab() === 'PENDING' ? 'No appeal waiting' : 'Nothing here'"
             message="Appeals from suspended users appear here." /></div>
      } @else {
        <div class="grid ur-stagger">
          @for (a of rows(); track a.id) {
            <article class="ur-card card">
              <header>
                <app-avatar [name]="a.userName" [size]="44" />
                <div class="who">
                  <a [routerLink]="['/admin/reputation/users', a.userId]" class="name">{{ a.userName }}</a>
                  <span class="ur-muted">{{ a.userEmail }} · {{ a.createdAt | date: 'd MMM y, HH:mm' }}</span>
                </div>
                <app-status-chip [value]="a.status" [label]="pretty(a.status)" [tone]="tone(a.status)" />
              </header>
              <blockquote>{{ a.message }}</blockquote>
              @if (a.status === 'PENDING') {
                <mat-form-field appearance="outline" subscriptSizing="dynamic">
                  <mat-label>Note to the user (needed to reject)</mat-label>
                  <textarea matInput rows="2" maxlength="1000" [(ngModel)]="notes[a.id]"></textarea>
                </mat-form-field>
                <footer>
                  <button mat-stroked-button class="reject" (click)="decide(a, 'REJECTED')" [disabled]="busy() || !notes[a.id]?.trim()"><mat-icon>close</mat-icon> Reject</button>
                  <button mat-flat-button class="accept" (click)="decide(a, 'ACCEPTED')" [disabled]="busy()"><mat-icon>check</mat-icon> Accept</button>
                </footer>
              } @else if (a.adminNote) { <p class="note"><mat-icon>sticky_note_2</mat-icon>{{ a.adminNote }}</p> }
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
    .who { display: flex; flex-direction: column; flex: 1; min-width: 0; overflow-wrap: anywhere; }
    .name { font-weight: 600; font-size: 15px; color: #101828; text-decoration: none; }
    .name:hover { color: #2f6bff; }
    blockquote { margin: 0; padding: 12px 14px; border-left: 3px solid #c8d6ff; border-radius: 4px 12px 12px 4px; background: #f8f9ff;
      color: #344054; line-height: 1.55; white-space: pre-line; overflow-wrap: anywhere; font-size: 14px; }
    .note { display: flex; gap: 6px; margin: 0; font-size: 13px; color: #667085; }
    .note mat-icon { font-size: 16px; width: 16px; height: 16px; }
    footer { display: flex; justify-content: flex-end; gap: 8px; margin-top: auto; }
    .pag { padding: 0 8px; }
  `,
})
export class AppealsPage implements OnInit {
  private readonly api = inject(AppealsApi);
  private readonly toast = inject(ToastService);
  protected readonly tabs = TABS;
  protected readonly tone = applicationStatusTone;
  protected readonly pretty = label;
  protected readonly loading = signal(true);
  protected readonly error = signal<unknown>(null);
  protected readonly busy = signal(false);
  protected readonly tab = signal<AppealStatus>('PENDING');
  protected readonly rows = signal<Appeal[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly notes: Record<string, string> = {};
  protected size = 20;

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    this.api.list({ status: this.tab(), page: this.page(), size: this.size }).subscribe({
      next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.loading.set(false); },
      error: (e) => { this.error.set(e); this.loading.set(false); },
    });
  }

  selectTab(t: AppealStatus): void { this.tab.set(t); this.page.set(0); this.load(); }
  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }

  decide(a: Appeal, status: 'ACCEPTED' | 'REJECTED'): void {
    this.busy.set(true);
    this.api.decide(a.id, status, this.notes[a.id]?.trim() || null).subscribe({
      next: () => { this.toast.success(status === 'ACCEPTED' ? 'Accepted: account reactivated' : 'Appeal rejected'); this.busy.set(false); this.load(); },
      error: () => this.busy.set(false),
    });
  }
}
