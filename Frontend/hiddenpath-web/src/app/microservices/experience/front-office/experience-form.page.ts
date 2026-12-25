import { Component, DestroyRef, ElementRef, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { EmptyState } from '@shared/ui/empty-state';
import { ToastService } from '@shared/ui/toast.service';
import { CategoriesApi } from '../data-access/categories.api';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Category, ExperienceRequest } from '../data-access/models';
import { ExperienceImagesApi } from '../data-access/images.api';
import { checkImageFile, ExperienceImagesComponent, resizeToDataUrl } from '../ui/experience-images';

/** Same rules as ExperienceCreateRequest (backend) and the automatic moderation. */
export const EXPERIENCE_RULES = {
  titleMin: 5,
  titleMax: 255,
  descriptionMin: 30,
  cityMax: 255,
} as const;

/** Trimmed length >= min (the backend trims before validating). */
function minTrimmed(min: number) {
  return (c: AbstractControl<string>): ValidationErrors | null =>
    (c.value ?? '').trim().length > 0 && (c.value ?? '').trim().length < min
      ? { minlength: { requiredLength: min, actualLength: c.value.trim().length } } : null;
}

/** POST /api/experiences (new) or PUT /api/experiences/:id (edit). The guide comes from the JWT. */
@Component({
  selector: 'app-experience-form',
  imports: [
    ExperienceImagesComponent, ReactiveFormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatIconModule,
    MatInputModule, MatSelectModule, MatProgressSpinnerModule, EmptyState,
  ],
  template: `
    <div class="ex-page">
      <a class="ex-back" routerLink="/app/experiences/mine"><mat-icon aria-hidden="true">arrow_back</mat-icon> Back to my experiences</a>
      <section class="ex-hero">
        <span class="ex-kicker">Guide space</span>
        <h1 class="ex-hero-title">{{ id() ? 'Edit experience' : 'New experience' }}</h1>
        <p class="ex-muted">Describe what travelers will live</p>
      </section>

      @if (loading()) {
        <div class="ex-loading" role="status" aria-live="polite"><mat-spinner diameter="40" /> Loading the experience...</div>
      } @else if (notFound()) {
        <app-empty-state icon="search_off" message="This experience does not exist or you cannot edit it.">
          <a mat-stroked-button routerLink="/app/experiences/mine">Back to my experiences</a>
        </app-empty-state>
      } @else {
        <div class="ex-grid-12">
          <form class="ex-panel ex-pad ex-span-8 ex-form" [formGroup]="form" (ngSubmit)="submit()" novalidate aria-label="Experience form">
            <h2 class="ex-section-title">Basics</h2>
            <mat-form-field>
              <mat-label>Title</mat-label>
              <input matInput formControlName="title" [maxlength]="rules.titleMax" required />
              <mat-hint align="end">{{ form.controls.title.value.length }}/{{ rules.titleMax }}</mat-hint>
              @if (form.controls.title.hasError('required')) { <mat-error>The title is required.</mat-error> }
              @if (form.controls.title.hasError('minlength')) { <mat-error>At least {{ rules.titleMin }} characters.</mat-error> }
              @if (form.controls.title.hasError('maxlength')) { <mat-error>At most {{ rules.titleMax }} characters.</mat-error> }
              @if (serverErrors()['title']; as m) { <mat-error>{{ m }}</mat-error> }
            </mat-form-field>
            <mat-form-field>
              <mat-label>Description</mat-label>
              <textarea matInput rows="6" formControlName="description" required></textarea>
              <mat-hint align="end">{{ form.controls.description.value.trim().length }} (min {{ rules.descriptionMin }})</mat-hint>
              @if (form.controls.description.hasError('required')) { <mat-error>The description is required.</mat-error> }
              @if (form.controls.description.hasError('minlength')) { <mat-error>At least {{ rules.descriptionMin }} characters.</mat-error> }
            </mat-form-field>
            <div class="ex-form-row">
              <mat-form-field>
                <mat-label>City</mat-label>
                <input matInput formControlName="city" [maxlength]="rules.cityMax" required />
                @if (form.controls.city.hasError('required')) { <mat-error>The city is required.</mat-error> }
              </mat-form-field>
              <mat-form-field>
                <mat-label>Category</mat-label>
                <mat-select formControlName="categoryId" required>
                  @for (c of categories(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
                </mat-select>
                @if (form.controls.categoryId.hasError('required')) { <mat-error>Choose a category.</mat-error> }
              </mat-form-field>
            </div>
            <h2 class="ex-section-title">Practical details</h2>
            <div class="ex-form-row">
              <mat-form-field>
                <mat-label>Price (EUR)</mat-label>
                <input matInput type="number" min="0.01" step="0.01" formControlName="price" required />
                @if (form.controls.price.hasError('required')) { <mat-error>The price is required.</mat-error> }
                @if (form.controls.price.hasError('min')) { <mat-error>The price must be greater than 0.</mat-error> }
              </mat-form-field>
              <mat-form-field>
                <mat-label>Duration (minutes)</mat-label>
                <input matInput type="number" min="1" step="1" formControlName="durationMinutes" required />
                @if (form.controls.durationMinutes.hasError('required')) { <mat-error>The duration is required.</mat-error> }
                @if (form.controls.durationMinutes.hasError('min')) { <mat-error>At least 1 minute.</mat-error> }
              </mat-form-field>
              <mat-form-field>
                <mat-label>Max participants</mat-label>
                <input matInput type="number" min="1" step="1" formControlName="maxParticipants" required />
                @if (form.controls.maxParticipants.hasError('required')) { <mat-error>The group size is required.</mat-error> }
                @if (form.controls.maxParticipants.hasError('min')) { <mat-error>At least 1 participant.</mat-error> }
              </mat-form-field>
            </div>
            @if (!id()) {
              <h2 class="ex-section-title">Photo</h2>
              <input #photoInput class="ex-photo-file" type="file" accept="image/jpeg,image/png,image/webp"
                     (change)="onPhoto($event)" aria-label="Choose a photo from your computer" />
              @if (photoPreview(); as src) {
                <div class="ex-photo-preview">
                  <img [src]="src" alt="Preview of the selected photo" />
                  <div class="ex-photo-side">
                    <p class="ex-photo-name">{{ photoName() }}</p>
                    <div class="ex-photo-actions">
                      <button mat-stroked-button type="button" (click)="photoInput.click()">Change photo</button>
                      <button mat-button type="button" (click)="clearPhoto(photoInput)">Remove</button>
                    </div>
                  </div>
                </div>
              } @else {
                <div class="ex-photo-pick">
                  <button mat-stroked-button type="button" (click)="photoInput.click()">
                    <mat-icon>add_photo_alternate</mat-icon> Choose a photo
                  </button>
                  <span class="ex-muted">JPG, PNG or WebP, 5 MB maximum. Used as the cover.</span>
                </div>
              }
              @if (photoError(); as msg) { <p class="ex-photo-error" role="alert">{{ msg }}</p> }
            }
            <div class="ex-form-actions">
              <a mat-button routerLink="/app/experiences/mine">Cancel</a>
              <button mat-flat-button type="submit" [disabled]="saving()" [attr.aria-busy]="saving()">
                {{ saving() ? 'Saving...' : id() ? 'Save' : 'Create' }}
              </button>
            </div>
          </form>
          @if (id(); as eid) {
            <app-experience-images class="ex-span-8" [experienceId]="eid" />
          }

          <aside class="ex-panel ex-pad ex-span-4" aria-label="Tips">
            <h2 class="ex-section-title">Tips</h2>
            <ul class="ex-tips">
              <li>Use a clear title ({{ rules.titleMin }} characters minimum).</li>
              <li>Describe the meeting point, the steps and what is included ({{ rules.descriptionMin }} characters minimum).</li>
              <li>Add at least one photo from your computer (JPG, PNG or WebP, 5 MB max): it is required to pass the automatic review. You can add more photos later from Edit.</li>
              <li>Submit from "My experiences" when you are ready.</li>
            </ul>
          </aside>
        </div>
      }
    </div>
  `,
  styles: `
    .ex-loading { display: flex; align-items: center; gap: 12px; padding: 24px; }
    .ex-photo-file { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }
    .ex-photo-pick { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }
    .ex-photo-preview { display: flex; gap: 16px; align-items: flex-start; flex-wrap: wrap; }
    .ex-photo-preview img { width: 240px; max-width: 100%; aspect-ratio: 16 / 9; object-fit: cover; border-radius: 12px; border: 1px solid #e5e7eb; }
    .ex-photo-side { display: flex; flex-direction: column; gap: 8px; flex: 1; min-width: 200px; }
    .ex-photo-name { margin: 0; font-size: 13px; word-break: break-all; }
    .ex-photo-actions { display: flex; gap: 8px; flex-wrap: wrap; }
    .ex-photo-error { margin: 0; font-size: 13px; color: var(--mat-sys-error, #b3261e); }
  `,
})
export class ExperienceFormPage implements OnInit {
  readonly id = input<string>();

  private readonly api = inject(ExperiencesApi);
  private readonly imagesApi = inject(ExperienceImagesApi);
  private readonly categoriesApi = inject(CategoriesApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host: ElementRef<HTMLElement> = inject(ElementRef);

  protected readonly rules = EXPERIENCE_RULES;
  protected readonly categories = signal<Category[]>([]);
  protected readonly saving = signal(false);
  protected readonly loading = signal(false);
  protected readonly notFound = signal(false);
  protected readonly serverErrors = signal<Record<string, string>>({});
  /** Photo chosen on creation: uploaded (as cover) right after POST /api/experiences. */
  protected readonly photoPreview = signal<string | null>(null);
  protected readonly photoName = signal('');
  protected readonly photoError = signal<string | null>(null);
  private photo: File | null = null;
  /** Browser-side resize (replaced in unit tests: jsdom has no canvas). */
  resize: (file: File) => Promise<string> = (file) => resizeToDataUrl(file, 1600, 0.85);

  readonly form = this.fb.group({
    title: ['', [Validators.required, minTrimmed(EXPERIENCE_RULES.titleMin), Validators.maxLength(EXPERIENCE_RULES.titleMax)]],
    description: ['', [Validators.required, minTrimmed(EXPERIENCE_RULES.descriptionMin)]],
    city: ['', [Validators.required, Validators.maxLength(EXPERIENCE_RULES.cityMax)]],
    categoryId: ['', Validators.required],
    price: this.fb.control<number | null>(null, [Validators.required, Validators.min(0.01)]),
    durationMinutes: this.fb.control<number | null>(null, [Validators.required, Validators.min(1)]),
    maxParticipants: this.fb.control<number | null>(null, [Validators.required, Validators.min(1)]),
  });

  ngOnInit(): void {
    this.categoriesApi.list().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: (c) => this.categories.set(c) });
    const id = this.id();
    if (id) {
      this.loading.set(true);
      this.api.get(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (e) => {
          this.form.patchValue(e);
          this.loading.set(false);
        },
        error: (err: HttpErrorResponse) => {
          this.loading.set(false);
          this.notFound.set(err.status === 404 || err.status === 403);
        },
      });
    }
  }

  /** Request body: no guideId, the backend reads it from the JWT. */
  body(): ExperienceRequest {
    const v = this.form.getRawValue();
    return {
      title: v.title.trim(),
      description: v.description.trim(),
      city: v.city.trim(),
      categoryId: v.categoryId,
      price: Number(v.price),
      durationMinutes: Number(v.durationMinutes),
      maxParticipants: Number(v.maxParticipants),
    };
  }

  protected onPhoto(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) { return; }
    const error = checkImageFile(file);
    if (error) { this.photoError.set(error); return; }
    this.photoError.set(null);
    this.setPhoto(file);
  }

  protected clearPhoto(input: HTMLInputElement): void {
    input.value = '';
    this.setPhoto(null);
  }

  private setPhoto(file: File | null): void {
    const old = this.photoPreview();
    if (old) { URL.revokeObjectURL(old); }
    this.photo = file;
    this.photoName.set(file?.name ?? '');
    this.photoPreview.set(file ? URL.createObjectURL(file) : null);
  }

  /** After creation: upload the chosen photo as cover, then open the experience. */
  private afterCreate(experienceId: string): void {
    const file = this.photo;
    if (!file) {
      this.saving.set(false);
      this.toast.success('Experience created');
      this.router.navigate(['/app/experiences', experienceId]);
      return;
    }
    this.resize(file)
      .then((url) => this.imagesApi.create(experienceId, { url, cover: true })
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: () => {
            this.saving.set(false);
            this.setPhoto(null);
            this.toast.success('Experience created with its photo');
            this.router.navigate(['/app/experiences', experienceId]);
          },
          error: () => this.photoFailed(experienceId),
        }))
      .catch(() => this.photoFailed(experienceId));
  }

  private photoFailed(experienceId: string): void {
    this.saving.set(false);
    this.toast.error('Experience created, but the photo could not be uploaded. Add it again from Edit.');
    this.router.navigate(['/app/experiences', experienceId, 'edit']);
  }

  submit(): void {
    const missingPhoto = !this.id() && !this.photo;
    if (missingPhoto) {
      this.photoError.set('Add a photo: it is required to pass the automatic review.');
    }
    if (this.form.invalid || missingPhoto) {
      this.form.markAllAsTouched();
      queueMicrotask(() => this.host.nativeElement.querySelector<HTMLElement>('.ng-invalid[formControlName]')?.focus());
      return;
    }
    const id = this.id();
    this.saving.set(true);
    this.serverErrors.set({});
    (id ? this.api.update(id, this.body()) : this.api.create(this.body()))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (e) => {
          if (!id) { this.afterCreate(e.id); return; }
          this.saving.set(false);
          this.toast.success('Experience saved');
          this.router.navigate(['/app/experiences', e.id]);
        },
        error: (err: HttpErrorResponse) => {
          this.saving.set(false);
          const details = err.error?.details;
          if (err.status === 400 && details && typeof details === 'object') {
            this.serverErrors.set(details as Record<string, string>);
          }
        },
      });
  }
}

