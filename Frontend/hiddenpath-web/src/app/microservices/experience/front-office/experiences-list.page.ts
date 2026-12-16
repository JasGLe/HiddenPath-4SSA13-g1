import { Component, inject, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { EmptyState } from '@shared/ui/empty-state';
import { PageHeader } from '@shared/ui/page-header';
import { CategoriesApi } from '../data-access/categories.api';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Category, Experience } from '../data-access/models';

/** GET /api/experiences?status=PUBLISHED with filters. */
@Component({
  selector: 'app-experiences-list',
  imports: [
    ReactiveFormsModule, RouterLink, CurrencyPipe, MatCardModule, MatButtonModule, MatFormFieldModule,
    MatInputModule, MatSelectModule, MatPaginatorModule, MatProgressSpinnerModule, PageHeader, EmptyState,
  ],
  template: `
    <div class="page">
      <app-page-header title="Discover experiences" subtitle="Local experiences hosted by our guides" />

      <form class="filters" [formGroup]="form" (ngSubmit)="load(0)">
        <mat-form-field><mat-label>Search</mat-label><input matInput formControlName="q" /></mat-form-field>
        <mat-form-field><mat-label>City</mat-label><input matInput formControlName="city" /></mat-form-field>
        <mat-form-field>
          <mat-label>Category</mat-label>
          <mat-select formControlName="categoryId">
            <mat-option value="">All</mat-option>
            @for (c of categories(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field class="price"><mat-label>Min price</mat-label><input matInput type="number" min="0" formControlName="minPrice" /></mat-form-field>
        <mat-form-field class="price"><mat-label>Max price</mat-label><input matInput type="number" min="0" formControlName="maxPrice" /></mat-form-field>
        <button mat-flat-button type="submit">Search</button>
      </form>

      @if (loading()) { <mat-spinner diameter="40" /> }
      @else if (items().length === 0) {
        <app-empty-state icon="explore_off" message="No experience matches your search." />
      } @else {
        <div class="grid">
          @for (e of items(); track e.id) {
            <mat-card class="card">
              @if (e.coverImageUrl) { <img mat-card-image [src]="e.coverImageUrl" [alt]="e.title" /> }
              <mat-card-header>
                <mat-card-title>{{ e.title }}</mat-card-title>
                <mat-card-subtitle>{{ e.city }}@if (e.categoryName) { · {{ e.categoryName }} }</mat-card-subtitle>
              </mat-card-header>
              <mat-card-content>
                <p class="muted">{{ e.durationMinutes }} min · up to {{ e.maxParticipants }} people</p>
                <strong>{{ e.price | currency: 'EUR' }}</strong>
              </mat-card-content>
              <mat-card-actions align="end">
                <a mat-flat-button [routerLink]="['/app/experiences', e.id]">View</a>
              </mat-card-actions>
            </mat-card>
          }
        </div>
        <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" hidePageSize (page)="onPage($event)" />
      }
    </div>
  `,
  styles: `
    .filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; margin: 16px 0 8px; }
    .price { width: 130px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 16px; }
    .card { display: flex; flex-direction: column; justify-content: space-between; }
  `,
})
export class ExperiencesListPage implements OnInit {
  private readonly api = inject(ExperiencesApi);
  private readonly categoriesApi = inject(CategoriesApi);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly size = 12;
  protected readonly items = signal<Experience[]>([]);
  protected readonly categories = signal<Category[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  protected readonly loading = signal(true);

  protected readonly form = this.fb.group({
    q: '',
    city: '',
    categoryId: '',
    minPrice: this.fb.control<number | null>(null),
    maxPrice: this.fb.control<number | null>(null),
  });

  ngOnInit(): void {
    this.categoriesApi.list().subscribe({ next: (c) => this.categories.set(c) });
    this.load(0);
  }

  protected load(index: number): void {
    this.loading.set(true);
    this.api
      .search({ ...this.form.getRawValue(), status: 'PUBLISHED', page: index, size: this.size, sort: 'title,asc' })
      .subscribe({
        next: (p) => {
          this.items.set(p.content);
          this.total.set(p.totalElements);
          this.page.set(index);
          this.loading.set(false);
        },
        error: () => this.loading.set(false),
      });
  }

  protected onPage(e: PageEvent): void {
    this.load(e.pageIndex);
  }
}