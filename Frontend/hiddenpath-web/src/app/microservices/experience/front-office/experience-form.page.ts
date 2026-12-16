import { Component, inject, input, OnInit, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { CurrentUserStore } from '@ms/user-reputation';
import { PageHeader } from '@shared/ui/page-header';
import { ToastService } from '@shared/ui/toast.service';
import { CategoriesApi } from '../data-access/categories.api';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Category } from '../data-access/models';

/** POST /api/experiences (new) or PUT /api/experiences/:id (edit). */
@Component({
  selector: 'app-experience-form',
  imports: [ReactiveFormsModule, RouterLink, MatCardModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, PageHeader],
  template: `
    <div class="page">
      <app-page-header [title]="id() ? 'Edit experience' : 'New experience'" subtitle="Describe what travelers will live" />
      <mat-card class="card">
        <form class="form" [formGroup]="form" (ngSubmit)="submit()">
          <mat-form-field><mat-label>Title</mat-label><input matInput formControlName="title" maxlength="255" /></mat-form-field>
          <mat-form-field><mat-label>Description</mat-label><textarea matInput rows="5" formControlName="description"></textarea></mat-form-field>
          <div class="row">
            <mat-form-field><mat-label>City</mat-label><input matInput formControlName="city" maxlength="255" /></mat-form-field>
            <mat-form-field>
              <mat-label>Category</mat-label>
              <mat-select formControlName="categoryId">
                @for (c of categories(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
              </mat-select>
            </mat-form-field>
          </div>
          <div class="row">
            <mat-form-field><mat-label>Price</mat-label><input matInput type="number" min="0" step="0.01" formControlName="price" /></mat-form-field>
            <mat-form-field><mat-label>Duration (minutes)</mat-label><input matInput type="number" min="1" formControlName="durationMinutes" /></mat-form-field>
            <mat-form-field><mat-label>Max participants</mat-label><input matInput type="number" min="1" formControlName="maxParticipants" /></mat-form-field>
          </div>
          <div class="actions">
            <a mat-button routerLink="/app/experiences/mine">Cancel</a>
            <button mat-flat-button type="submit" [disabled]="form.invalid || saving()">{{ id() ? 'Save' : 'Create' }}</button>
          </div>
        </form>
      </mat-card>
    </div>
  `,
  styles: `
    .card { max-width: 820px; margin-top: 16px; padding: 16px; }
    .form { display: flex; flex-direction: column; gap: 4px; }
    .row { display: flex; flex-wrap: wrap; gap: 12px; } .row mat-form-field { flex: 1 1 180px; }
    .actions { display: flex; justify-content: flex-end; gap: 8px; }
  `,
})
export class ExperienceFormPage implements OnInit {
  readonly id = input<string>();

  private readonly api = inject(ExperiencesApi);
  private readonly categoriesApi = inject(CategoriesApi);
  private readonly me = inject(CurrentUserStore);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly categories = signal<Category[]>([]);
  protected readonly saving = signal(false);

  protected readonly form = this.fb.group({
    title: ['', [Validators.required, Validators.maxLength(255)]],
    description: ['', Validators.required],
    city: ['', [Validators.required, Validators.maxLength(255)]],
    categoryId: ['', Validators.required],
    price: this.fb.control<number | null>(null, [Validators.required, Validators.min(0)]),
    durationMinutes: this.fb.control<number | null>(null, [Validators.required, Validators.min(1)]),
    maxParticipants: this.fb.control<number | null>(null, [Validators.required, Validators.min(1)]),
  });

  async ngOnInit(): Promise<void> {
    this.categoriesApi.list().subscribe({ next: (c) => this.categories.set(c) });
    try { await this.me.load(); } catch { /* handled by interceptor */ }
    const id = this.id();
    if (id) {
      this.api.get(id).subscribe((e) => this.form.patchValue(e));
    }
  }

  protected submit(): void {
    const guideId = this.me.id();
    if (!guideId) { this.toast.error('Your profile is not loaded yet.'); return; }
    const v = this.form.getRawValue();
    const body = {
      guideId,
      title: v.title.trim(),
      description: v.description.trim(),
      city: v.city.trim(),
      categoryId: v.categoryId,
      price: Number(v.price ?? 0),
      durationMinutes: Number(v.durationMinutes ?? 1),
      maxParticipants: Number(v.maxParticipants ?? 1),
    };
    const id = this.id();
    this.saving.set(true);
    (id ? this.api.update(id, body) : this.api.create(body)).subscribe({
      next: (e) => {
        this.toast.success(id ? 'Experience saved' : 'Experience created');
        this.router.navigate(['/app/experiences', e.id]);
      },
      error: () => this.saving.set(false),
    });
  }
}