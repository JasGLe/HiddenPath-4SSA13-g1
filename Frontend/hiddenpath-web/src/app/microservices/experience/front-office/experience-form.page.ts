import { Component, inject, input, OnInit, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { CurrentUserStore } from '@ms/user-reputation';
import { ToastService } from '@shared/ui/toast.service';
import { CategoriesApi } from '../data-access/categories.api';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Category } from '../data-access/models';
import { ExperienceImagesComponent } from '../ui/experience-images';

/** POST /api/experiences (new) or PUT /api/experiences/:id (edit). */
@Component({
  selector: 'app-experience-form',
  imports: [ExperienceImagesComponent, ReactiveFormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule],
  template: `
    <div class="ex-page">
      <a class="ex-back" routerLink="/app/experiences/mine"><mat-icon>arrow_back</mat-icon> Back to my experiences</a>
      <section class="ex-hero">
        <span class="ex-kicker">Guide space</span>
        <h1 class="ex-hero-title">{{ id() ? 'Edit experience' : 'New experience' }}</h1>
        <p class="ex-muted">Describe what travelers will live</p>
      </section>

      <div class="ex-grid-12">
        <form class="ex-panel ex-pad ex-span-8 ex-form" [formGroup]="form" (ngSubmit)="submit()">
          <h2 class="ex-section-title">Basics</h2>
          <mat-form-field><mat-label>Title</mat-label><input matInput formControlName="title" maxlength="255" /></mat-form-field>
          <mat-form-field><mat-label>Description</mat-label><textarea matInput rows="6" formControlName="description"></textarea></mat-form-field>
          <div class="ex-form-row">
            <mat-form-field><mat-label>City</mat-label><input matInput formControlName="city" maxlength="255" /></mat-form-field>
            <mat-form-field>
              <mat-label>Category</mat-label>
              <mat-select formControlName="categoryId">
                @for (c of categories(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
              </mat-select>
            </mat-form-field>
          </div>
          <h2 class="ex-section-title">Practical details</h2>
          <div class="ex-form-row">
            <mat-form-field><mat-label>Price</mat-label><input matInput type="number" min="0" step="0.01" formControlName="price" /></mat-form-field>
            <mat-form-field><mat-label>Duration (minutes)</mat-label><input matInput type="number" min="1" formControlName="durationMinutes" /></mat-form-field>
            <mat-form-field><mat-label>Max participants</mat-label><input matInput type="number" min="1" formControlName="maxParticipants" /></mat-form-field>
          </div>
          <div class="ex-form-actions">
            <a mat-button routerLink="/app/experiences/mine">Cancel</a>
            <button mat-flat-button type="submit" [disabled]="form.invalid || saving()">{{ id() ? 'Save' : 'Create' }}</button>
          </div>
        </form>
        @if (id(); as eid) {
          <app-experience-images class="ex-span-8" [experienceId]="eid" />
        }

        <aside class="ex-panel ex-pad ex-span-4">
          <h2 class="ex-section-title">Tips</h2>
          <ul class="ex-tips">
            <li>Use a clear title that says what travelers will do.</li>
            <li>Describe the meeting point, the steps and what is included.</li>
            <li>Set a realistic duration and group size.</li>
            <li>Publish from "My experiences" when you are ready.</li>
          </ul>
        </aside>
      </div>
    </div>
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