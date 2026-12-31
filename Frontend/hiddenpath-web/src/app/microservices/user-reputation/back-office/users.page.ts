import { Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatIconModule } from '@angular/material/icon';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { UsersApi } from '../data-access/users.api';
import { User, UserStatus } from '../data-access/models';
import { label, userStatusTone } from '../data-access/levels';
import { Avatar } from '../ui/avatar';
import { EmptyIllustration } from '@shared/ui/empty-illustration';
import { Unavailable } from '@shared/ui/unavailable';
import { TrustLevelBadge } from '../ui/level-badges';

/** GET /api/users?status=&q=&page= (admin) */
@Component({
  selector: 'app-users-admin',
  imports: [DatePipe, RouterLink, ReactiveFormsModule, MatTableModule, MatPaginatorModule, MatButtonToggleModule, MatFormFieldModule,
    MatInputModule, MatIconModule, PageHeader, StatusChip, TrustLevelBadge, Avatar, EmptyIllustration, Unavailable],
  template: `
    <div class="ur-page">
      <app-page-header title="Users" [subtitle]="loading() ? 'Loading…' : error() ? '' : total() + ' user' + (total() === 1 ? '' : 's') + ' on HiddenPath'" />
      <div class="filters">
        <mat-form-field appearance="outline" class="search ur-search" subscriptSizing="dynamic" floatLabel="always">
          <mat-icon matPrefix>search</mat-icon>
          <input matInput [formControl]="q" placeholder="Search by name or email" aria-label="Search by name or email">
        </mat-form-field>
        <mat-button-toggle-group class="ur-segmented" hideSingleSelectionIndicator [value]="statusFilter()" (change)="setStatus($event.value)" aria-label="Status filter">
          <mat-button-toggle value="">All</mat-button-toggle>
          <mat-button-toggle value="ACTIVE">Active</mat-button-toggle>
          <mat-button-toggle value="SUSPENDED">Suspended</mat-button-toggle>
          <mat-button-toggle value="BANNED">Banned</mat-button-toggle>
        </mat-button-toggle-group>
      </div>
      <div class="ur-card ur-table-card">
        @if (loading()) {
          <div class="skel">@for (_ of [1, 2, 3, 4, 5]; track $index) { <div class="ur-skel" style="height: 44px"></div> }</div>
        } @else if (error()) {
          <app-unavailable title="Users unavailable" service="reputation" [error]="error()" (retry)="reload()" />
        } @else if (total() === 0) {
          <app-empty icon="person_search" title="No user found" message="Try another name or status filter." />
        } @else {
          <div class="ur-scroll">
            <table mat-table [dataSource]="rows()" class="ur-table">
              <ng-container matColumnDef="name"><th mat-header-cell *matHeaderCellDef>User</th>
                <td mat-cell *matCellDef="let u">
                  <a class="who" [routerLink]="[u.id]" (click)="$event.stopPropagation()">
                    <app-avatar [name]="u.firstName + ' ' + u.lastName" [src]="u.avatarUrl" [size]="36" />
                    <span class="who-text"><b>{{ u.firstName }} {{ u.lastName }}</b><span class="ur-muted">{{ u.email }}</span></span>
                  </a>
                </td></ng-container>
              <ng-container matColumnDef="country"><th mat-header-cell *matHeaderCellDef>Country</th><td mat-cell *matCellDef="let u">{{ u.country || '–' }}</td></ng-container>
              <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Status</th><td mat-cell *matCellDef="let u"><app-status-chip [value]="u.status" [label]="pretty(u.status)" [tone]="tone(u.status)" /></td></ng-container>
              <ng-container matColumnDef="trust"><th mat-header-cell *matHeaderCellDef>Trust level</th><td mat-cell *matCellDef="let u"><app-trust-level-badge [level]="u.trustLevel" /></td></ng-container>
              <ng-container matColumnDef="joined"><th mat-header-cell *matHeaderCellDef>Joined</th><td mat-cell *matCellDef="let u" class="ur-muted">{{ u.createdAt | date: 'd MMM y' }}</td></ng-container>
              <ng-container matColumnDef="go"><th mat-header-cell *matHeaderCellDef></th><td mat-cell *matCellDef="let u"><mat-icon class="chev">chevron_right</mat-icon></td></ng-container>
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
    .filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; }
    .search { width: 380px; max-width: 100%; flex: none; }
    .skel { display: flex; flex-direction: column; gap: 12px; padding: 20px; }
    .who { display: flex; align-items: center; gap: 12px; text-decoration: none; color: inherit; padding: 6px 0; }
    .who-text { display: flex; flex-direction: column; } .who-text b { font-weight: 600; color: #101828; }
    .chev { color: #c0c6d0; vertical-align: middle; }
  `,
})
export class UsersPage implements OnInit {
  /** ?status= from the overview tiles */
  readonly status = input<string>();
  private readonly api = inject(UsersApi);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly cols = ['name', 'country', 'status', 'trust', 'joined', 'go'];
  protected readonly loading = signal(true);
  protected readonly error = signal<unknown>(null);
  protected readonly pretty = label;
  protected readonly tone = userStatusTone;
  protected readonly q = new FormControl('', { nonNullable: true });
  protected readonly statusFilter = signal<string>('');
  protected readonly rows = signal<User[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected size = 20;

  ngOnInit(): void {
    this.statusFilter.set(this.status() ?? '');
    this.q.valueChanges.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => { this.page.set(0); this.load(); });
    this.load();
  }

  load(): void {
    this.api.list({ status: (this.statusFilter() || null) as UserStatus | null, q: this.q.value, page: this.page(), size: this.size })
      .subscribe({
        next: (p) => { this.rows.set(p.content); this.total.set(p.totalElements); this.error.set(null); this.loading.set(false); },
        error: (e) => { this.error.set(e); this.loading.set(false); },
      });
  }

  reload(): void { this.loading.set(true); this.load(); }
  setStatus(s: string): void { this.statusFilter.set(s); this.page.set(0); this.load(); }
  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }
  open(u: User): void { this.router.navigate(['/admin/reputation/users', u.id]); }
}
