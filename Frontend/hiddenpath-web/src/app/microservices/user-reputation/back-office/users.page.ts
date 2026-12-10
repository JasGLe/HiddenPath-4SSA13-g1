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
import { MatCardModule } from '@angular/material/card';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { UsersApi } from '../data-access/users.api';
import { User, UserStatus } from '../data-access/models';
import { userStatusTone } from '../data-access/levels';
import { TrustLevelBadge } from '../ui/level-badges';

/** GET /api/users?status=&q=&page= (admin) */
@Component({
  selector: 'app-users-admin',
  imports: [DatePipe, RouterLink, ReactiveFormsModule, MatTableModule, MatPaginatorModule, MatButtonToggleModule, MatFormFieldModule,
    MatInputModule, MatIconModule, MatCardModule, PageHeader, StatusChip, TrustLevelBadge],
  template: `
    <div class="page">
      <app-page-header title="Users" [subtitle]="total() + ' user(s)'" />
      <div class="filters">
        <mat-form-field appearance="outline" class="search" subscriptSizing="dynamic">
          <mat-label>Search by name or email</mat-label>
          <mat-icon matPrefix>search</mat-icon>
          <input matInput [formControl]="q">
        </mat-form-field>
        <mat-button-toggle-group [value]="statusFilter()" (change)="setStatus($event.value)" aria-label="Status filter">
          <mat-button-toggle value="">All</mat-button-toggle>
          <mat-button-toggle value="ACTIVE">Active</mat-button-toggle>
          <mat-button-toggle value="SUSPENDED">Suspended</mat-button-toggle>
          <mat-button-toggle value="BANNED">Banned</mat-button-toggle>
        </mat-button-toggle-group>
      </div>
      <mat-card class="table-box card">
        <table mat-table [dataSource]="rows()" class="full">
          <ng-container matColumnDef="name"><th mat-header-cell *matHeaderCellDef>Name</th>
            <td mat-cell *matCellDef="let u"><a [routerLink]="[u.id]">{{ u.firstName }} {{ u.lastName }}</a></td></ng-container>
          <ng-container matColumnDef="email"><th mat-header-cell *matHeaderCellDef>Email</th><td mat-cell *matCellDef="let u">{{ u.email }}</td></ng-container>
          <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Status</th><td mat-cell *matCellDef="let u"><app-status-chip [value]="u.status" [tone]="tone(u.status)" /></td></ng-container>
          <ng-container matColumnDef="trust"><th mat-header-cell *matHeaderCellDef>Trust level</th><td mat-cell *matCellDef="let u"><app-trust-level-badge [level]="u.trustLevel" /></td></ng-container>
          <ng-container matColumnDef="joined"><th mat-header-cell *matHeaderCellDef>Joined</th><td mat-cell *matCellDef="let u">{{ u.createdAt | date: 'mediumDate' }}</td></ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols" class="click" (click)="open(row)"></tr>
        </table>
        <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
      </mat-card>
    </div>
  `,
  styles: `
    .filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; }
    .search { flex: 1 1 280px; }
    .card { border-radius: 16px; }
    .click { cursor: pointer; }
    .click:hover { background: var(--mat-sys-surface-container); }
  `,
})
export class UsersPage implements OnInit {
  /** ?status= from the overview tiles */
  readonly status = input<string>();
  private readonly api = inject(UsersApi);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly cols = ['name', 'email', 'status', 'trust', 'joined'];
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
      .subscribe((p) => { this.rows.set(p.content); this.total.set(p.totalElements); });
  }

  setStatus(s: string): void { this.statusFilter.set(s); this.page.set(0); this.load(); }
  onPage(e: PageEvent): void { this.page.set(e.pageIndex); this.size = e.pageSize; this.load(); }
  open(u: User): void { this.router.navigate(['/admin/reputation/users', u.id]); }
}
