import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CurrencyPipe } from '@angular/common';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSelectModule } from '@angular/material/select';
import { debounceTime, distinctUntilChanged, map } from 'rxjs';
import { EmptyState } from '@shared/ui/empty-state';
import { CategoriesApi } from '../data-access/categories.api';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Category, Experience } from '../data-access/models';

export const SORT_OPTIONS = [
  { value: 'title,asc', label: 'Title (A-Z)' },
  { value: 'price,asc', label: 'Price: low to high' },
  { value: 'price,desc', label: 'Price: high to low' },
  { value: 'durationMinutes,asc', label: 'Shortest first' },
] as const;

/** minPrice <= maxPrice */
export function priceRangeValidator(group: AbstractControl): ValidationErrors | null {
  const min = group.get('minPrice')?.value;
  const max = group.get('maxPrice')?.value;
  return min != null && max != null && min !== '' && max !== '' && Number(min) > Number(max) ? { priceRange: true } : null;
}

type ListState = 'loading' | 'ready' | 'error';

/** GET /api/experiences (the backend only returns PUBLISHED to travelers) with filters in the URL. */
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

        <form class="ex-filters" [formGroup]="form" (ngSubmit)="search()" role="search" aria-label="Filter experiences">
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
          <mat-form-field subscriptSizing="dynamic">
            <mat-label>Sort by</mat-label>
            <mat-select formControlName="sort">
              @for (s of sortOptions; track s.value) { <mat-option [value]="s.value">{{ s.label }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <button mat-flat-button type="submit" [disabled]="form.invalid"><mat-icon aria-hidden="true">search</mat-icon> Search</button>
        </form>
        @if (form.hasError('priceRange')) {
          <p class="ex-error" role="alert">The minimum price must be lower than or equal to the maximum price.</p>
        }
      </section>

      @switch (state()) {
        @case ('loading') {
          <div class="ex-grid" role="status" aria-live="polite" aria-label="Loading experiences">
            @for (s of skeletons; track s) { <div class="ex-skel"></div> }
          </div>
        }
        @case ('error') {
          <app-empty-state icon="cloud_off" message="The experiences could not be loaded.">
            <button mat-stroked-button type="button" (click)="load(page())">Retry</button>
          </app-empty-state>
        }
        @default {
          @if (items().length === 0) {
            <app-empty-state icon="explore_off" message="No experience matches your search." />
          } @else {
            <p class="ex-muted" aria-live="polite">{{ total() }} experience(s) found</p>
            <div class="ex-grid ex-stagger">
              @for (e of items(); track e.id) {
                <article class="ex-card ex-lift" [attr.aria-label]="e.title">
                  <div class="ex-cover">
                    @if (e.coverImageUrl) { <img [src]="e.coverImageUrl" [alt]="'Cover of ' + e.title" loading="lazy" /> }
                    @else { <mat-icon aria-hidden="true">landscape</mat-icon> }
                    @if (e.categoryName) { <span class="ex-chip">{{ e.categoryName }}</span> }
                  </div>
                  <div class="ex-body">
                    <h3 class="ex-card-title">{{ e.title }}</h3>
                    <p class="ex-loc"><mat-icon aria-hidden="true">place</mat-icon>{{ e.city }}</p>
                    <div class="ex-meta">
                      <span><mat-icon aria-hidden="true">schedule</mat-icon>{{ e.durationMinutes }} min</span>
                      <span><mat-icon aria-hidden="true">group</mat-icon>up to {{ e.maxParticipants }}</span>
                    </div>
                  </div>
                  <div class="ex-foot">
                    <strong class="ex-price">{{ e.price | currency: 'EUR' }}</strong>
                    <a mat-flat-button [routerLink]="['/app/experiences', e.id]" [attr.aria-label]="'View ' + e.title">View</a>
                  </div>
                </article>
              }
            </div>
            <mat-paginator [length]="total()" [pageSize]="size" [pageIndex]="page()" hidePageSize (page)="onPage($event)"
                           aria-label="Experiences pages" />
          }
        }
      }
    </div>
  `,
  styles: `.ex-error { color: var(--mat-sys-error); margin: 8px 0 0; }`,
})
export class ExperiencesListPage implements OnInit {
  private readonly api = inject(ExperiencesApi);
  private readonly categoriesApi = inject(CategoriesApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly size = 12;
  protected readonly sortOptions = SORT_OPTIONS;
  protected readonly skeletons = [1, 2, 3, 4, 5, 6];
  protected readonly items = signal<Experience[]>([]);
  protected readonly categories = signal<Category[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);
  readonly state = signal<ListState>('loading');

  readonly form = this.fb.group(
    {
      q: '',
      city: '',
      categoryId: '',
      minPrice: this.fb.control<number | null>(null),
      maxPrice: this.fb.control<number | null>(null),
      sort: 'title,asc',
    },
    { validators: priceRangeValidator },
  );

  ngOnInit(): void {
    this.categoriesApi.list().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: (c) => this.categories.set(c) });

    // URL -> form + search (back/forward buttons and shared links keep the filters)
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const num = (k: string) => (params.get(k) !== null && params.get(k) !== '' ? Number(params.get(k)) : null);
      this.form.patchValue({
        q: params.get('q') ?? '',
        city: params.get('city') ?? '',
        categoryId: params.get('categoryId') ?? '',
        minPrice: num('minPrice'),
        maxPrice: num('maxPrice'),
        sort: params.get('sort') ?? 'title,asc',
      }, { emitEvent: false });
      this.load(num('page') ?? 0);
    });

    // typing -> URL after 400 ms without change
    this.form.valueChanges
      .pipe(
        debounceTime(400),
        map(() => JSON.stringify(this.form.getRawValue())),
        distinctUntilChanged(),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => this.search());
  }

  /** Writes the filters in the query params; the queryParamMap subscription runs the search. */
  search(page = 0): void {
    if (this.form.invalid) return;
    const v = this.form.getRawValue();
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        q: v.q || null, city: v.city || null, categoryId: v.categoryId || null,
        minPrice: v.minPrice ?? null, maxPrice: v.maxPrice ?? null,
        sort: v.sort === 'title,asc' ? null : v.sort, page: page || null,
      },
      replaceUrl: true,
    });
  }

  load(index: number): void {
    if (this.form.invalid) return;
    this.state.set('loading');
    const { sort, ...filters } = this.form.getRawValue();
    this.api
      .search({ ...filters, status: 'PUBLISHED', page: index, size: this.size, sort })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (p) => {
          this.items.set(p.content);
          this.total.set(p.totalElements);
          this.page.set(index);
          this.state.set('ready');
        },
        error: () => this.state.set('error'),
      });
  }

  protected onPage(e: PageEvent): void {
    this.search(e.pageIndex);
  }
}
