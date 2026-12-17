import { Component, inject, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSelectModule } from '@angular/material/select';
import { EmptyState } from '@shared/ui/empty-state';
import { CategoriesApi } from '../data-access/categories.api';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Category, Experience } from '../data-access/models';

/** GET /api/experiences?status=PUBLISHED with filters. */
@Component({
  selector: 'app-experiences-list',
  imports: [
    ReactiveFormsModule, RouterLink, CurrencyPipe, MatButtonModule, MatFormFieldModule, MatIconModule,
    MatInputModule, MatSelectModule, MatPaginatorModule, EmptyState,
  ],
  template: `
    <div class="ex-page">
      <section class="ex-hero">
        <span class="ex-kicker">HiddenPath</span>
        <h1 class="ex-hero-title">Discover experiences</h1>
        <p class="ex-muted">Local experiences hosted by our guides</p>

        <form class="ex-filters" [formGroup]="form" (ngSubmit)="load(0)">
          <mat-form-field subscriptSizing="dynamic"><mat-label>Search</mat-label><input matInput formControlName="q" /></mat-form-field>
          <mat-form-field subscriptSizing="dynamic"><mat-label>City</mat-label><input matInput formControlName="city" /></mat-form-field>
          <mat-form-field subscriptSizing="dynamic">
            <mat-label>Category</mat-label>
            <mat-select formControlName="categoryId">
              <mat-option value="">All</mat-option>
              @for (c of categories(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field class="ex-price-field" subscriptSizing="dynamic"><mat-label>Min price</mat-label><input matInput type="number" min="0" formControlName="minPrice" /></mat-form-field>
          <mat-form-field class="ex-price-field" subscriptSizing="dynamic"><mat-label>Max price</mat-label><input matInput type="number" min="0" formControlName="maxPrice" /></mat-form-field>
          <button mat-flat-button type="submit"><mat-icon>search</mat-icon> Search</button>
        </form>
      </section>

      @if (loading()) {
        <div class="ex-grid">@for (s of skeletons; track s) { <div class="ex-skel"></div> }</div>
      } @else if (items().length === 0) {
        <app-empty-state icon="explore_off" message="No experience matches your search." />
      } @else {
        <p class="ex-muted">{{ total() }} experience(s) found</p>
        <div class="ex-grid ex-stagger">
          @for (e of items(); track e.id) {
            <article class="ex-card ex-lift">
              <div class="ex-cover">
                @if (e.coverImageUrl) { <img [src]="e.coverImageUrl" [alt]="e.title" loading="lazy" /> }
                @else { <mat-icon>landscape</mat-icon> }
                @if (e.categoryName) { <span class="ex-chip">{{ e.categoryName }}</span> }
              </div>
              <div class="ex-body">
                <h3 class="ex-card-title">{{ e.title }}</h3>
                <p class="ex-loc"><mat-icon>place</mat-icon>{{ e.city }}</p>
                <div class="ex-meta">
                  <span><mat-icon>schedule</mat-icon>{{ e.durationMinutes }} min</span>
                  <span><mat-icon>group</mat-icon>up to {{ e.maxParticipants }}</span>
                </div>
              </div>
              <div class="ex-foot">
                <strong class="ex-price">{{ e.price | currency: 'EUR' }}</strong>
                <a mat-flat-button [routerLink]="['/app/experiences', e.id]">View</a>
              </div>
            </article>
          }
        </div>
        <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" hidePageSize (page)="onPage($event)" />
      }
    </div>
  `,
})
export class ExperiencesListPage implements OnInit {
  private readonly api = inject(ExperiencesApi);
  private readonly categoriesApi = inject(CategoriesApi);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly size = 12;
  protected readonly skeletons = [1, 2, 3, 4, 5, 6];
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