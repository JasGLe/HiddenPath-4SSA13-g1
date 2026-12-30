import { Component, computed, DestroyRef, ElementRef, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { CurrencyPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { ToastService } from '@shared/ui/toast.service';
import { CategoriesApi } from '../data-access/categories.api';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Category, ExperienceRequest } from '../data-access/models';
import { ExperienceImagesApi } from '../data-access/images.api';
import { ExEmpty } from '../ui/ex-empty';
import { checkImageFile, ExperienceImagesComponent, IMAGE_MAX_BYTES, resizeToBlob } from '../ui/experience-images';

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
    ExperienceImagesComponent, ReactiveFormsModule, RouterLink, CurrencyPipe, MatButtonModule, MatFormFieldModule, MatIconModule,
    MatInputModule, MatSelectModule, MatProgressBarModule, MatProgressSpinnerModule, ExEmpty,
  ],
  template: `
    <div class="ex-page">
      <a class="ex-back" routerLink="/app/experiences/mine"><mat-icon aria-hidden="true">arrow_back</mat-icon> Back to my experiences</a>
      <section class="ex-hero">
        <span class="ex-kicker">Guide space</span>
        <h1 class="ex-hero-title">{{ id() ? 'Edit experience' : 'New experience' }}</h1>
        <p class="ex-muted">Describe what travelers will live. It is saved as a draft: you submit it for review when it is ready.</p>
      </section>

      @if (loading()) {
        <div class="ex-grid-12" role="status" aria-live="polite" aria-label="Loading the experience">
          <div class="ex-skel ex-skel-main ex-span-8"></div>
          <div class="ex-skel ex-skel-side ex-span-4"></div>
        </div>
      } @else if (notFound()) {
        <div class="ex-state">
          <app-ex-empty icon="search_off" title="Experience not found" message="This experience does not exist or you cannot edit it.">
            <a mat-flat-button routerLink="/app/experiences/mine">Back to my experiences</a>
          </app-ex-empty>
        </div>
      } @else {
        <div class="ex-grid-12">
          <div class="ex-span-8 fm-col">
            <form class="fm-form" [formGroup]="form" (ngSubmit)="submit()" novalidate aria-label="Experience form">

              <!-- 1. General information -->
              <section class="ex-panel ex-pad fm-section" aria-labelledby="fm-s1">
                <header class="fm-head">
                  <span class="fm-step" aria-hidden="true">1</span>
                  <div><h2 id="fm-s1" class="ex-section-title">General information</h2>
                    <p class="ex-muted">What travelers see first on the card.</p></div>
                </header>
                <mat-form-field appearance="outline" class="ex-field">
                  <mat-label>Title</mat-label>
                  <mat-icon matPrefix aria-hidden="true">title</mat-icon>
                  <input matInput formControlName="title" [maxlength]="rules.titleMax" required
                         placeholder="e.g. Sunrise kayak in Tabarka" aria-describedby="fm-title-hint" />
                  <mat-hint id="fm-title-hint">Between {{ rules.titleMin }} and {{ rules.titleMax }} characters.</mat-hint>
                  <mat-hint align="end" [class.fm-count-ok]="titleLength() >= rules.titleMin">{{ titleLength() }}/{{ rules.titleMax }}</mat-hint>
                  @if (form.controls.title.hasError('required')) { <mat-error>The title is required.</mat-error> }
                  @if (form.controls.title.hasError('minlength')) { <mat-error>At least {{ rules.titleMin }} characters.</mat-error> }
                  @if (form.controls.title.hasError('maxlength')) { <mat-error>At most {{ rules.titleMax }} characters.</mat-error> }
                  @if (serverErrors()['title']; as m) { <mat-error>{{ m }}</mat-error> }
                </mat-form-field>
                <mat-form-field appearance="outline" class="ex-field">
                  <mat-label>Description</mat-label>
                  <textarea matInput rows="6" formControlName="description" required
                            placeholder="Meeting point, steps, what is included..." aria-describedby="fm-desc-hint"></textarea>
                  <mat-hint id="fm-desc-hint">Meeting point, steps and what is included.</mat-hint>
                  <mat-hint align="end" [class.fm-count-ok]="descriptionLength() >= rules.descriptionMin">
                    {{ descriptionLength() }} / {{ rules.descriptionMin }} min
                  </mat-hint>
                  @if (form.controls.description.hasError('required')) { <mat-error>The description is required.</mat-error> }
                  @if (form.controls.description.hasError('minlength')) { <mat-error>At least {{ rules.descriptionMin }} characters.</mat-error> }
                  @if (serverErrors()['description']; as m) { <mat-error>{{ m }}</mat-error> }
                </mat-form-field>
                <mat-form-field appearance="outline" class="ex-field">
                  <mat-label>Category</mat-label>
                  <mat-icon matPrefix aria-hidden="true">category</mat-icon>
                  <mat-select formControlName="categoryId" required>
                    @for (c of categories(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
                  </mat-select>
                  <mat-hint>Helps travelers find it with the filters.</mat-hint>
                  @if (form.controls.categoryId.hasError('required')) { <mat-error>Choose a category.</mat-error> }
                  @if (serverErrors()['categoryId']; as m) { <mat-error>{{ m }}</mat-error> }
                </mat-form-field>
              </section>

              <!-- 2. Location -->
              <section class="ex-panel ex-pad fm-section" aria-labelledby="fm-s2">
                <header class="fm-head">
                  <span class="fm-step" aria-hidden="true">2</span>
                  <div><h2 id="fm-s2" class="ex-section-title">Location</h2>
                    <p class="ex-muted">The city where the experience takes place.</p></div>
                </header>
                <mat-form-field appearance="outline" class="ex-field">
                  <mat-label>City</mat-label>
                  <mat-icon matPrefix aria-hidden="true">place</mat-icon>
                  <input matInput formControlName="city" [maxlength]="rules.cityMax" required placeholder="e.g. Tabarka" />
                  @if (form.controls.city.hasError('required')) { <mat-error>The city is required.</mat-error> }
                  @if (serverErrors()['city']; as m) { <mat-error>{{ m }}</mat-error> }
                </mat-form-field>
              </section>

              <!-- 3. Price and duration -->
              <section class="ex-panel ex-pad fm-section" aria-labelledby="fm-s3">
                <header class="fm-head">
                  <span class="fm-step" aria-hidden="true">3</span>
                  <div><h2 id="fm-s3" class="ex-section-title">Price and duration</h2>
                    <p class="ex-muted">Price per person, length and group size.</p></div>
                </header>
                <div class="ex-form-row">
                  <mat-form-field appearance="outline" class="ex-field">
                    <mat-label>Price (EUR)</mat-label>
                    <mat-icon matPrefix aria-hidden="true">euro</mat-icon>
                    <input matInput type="number" min="0.01" step="0.01" formControlName="price" required />
                    <mat-hint>Per person.</mat-hint>
                    @if (form.controls.price.hasError('required')) { <mat-error>The price is required.</mat-error> }
                    @if (form.controls.price.hasError('min')) { <mat-error>The price must be greater than 0.</mat-error> }
                    @if (serverErrors()['price']; as m) { <mat-error>{{ m }}</mat-error> }
                  </mat-form-field>
                  <mat-form-field appearance="outline" class="ex-field">
                    <mat-label>Duration (minutes)</mat-label>
                    <mat-icon matPrefix aria-hidden="true">schedule</mat-icon>
                    <input matInput type="number" min="1" step="1" formControlName="durationMinutes" required />
                    <mat-hint>e.g. 90 for 1 h 30.</mat-hint>
                    @if (form.controls.durationMinutes.hasError('required')) { <mat-error>The duration is required.</mat-error> }
                    @if (form.controls.durationMinutes.hasError('min')) { <mat-error>At least 1 minute.</mat-error> }
                    @if (serverErrors()['durationMinutes']; as m) { <mat-error>{{ m }}</mat-error> }
                  </mat-form-field>
                  <mat-form-field appearance="outline" class="ex-field">
                    <mat-label>Max participants</mat-label>
                    <mat-icon matPrefix aria-hidden="true">group</mat-icon>
                    <input matInput type="number" min="1" step="1" formControlName="maxParticipants" required />
                    <mat-hint>Group size.</mat-hint>
                    @if (form.controls.maxParticipants.hasError('required')) { <mat-error>The group size is required.</mat-error> }
                    @if (form.controls.maxParticipants.hasError('min')) { <mat-error>At least 1 participant.</mat-error> }
                    @if (serverErrors()['maxParticipants']; as m) { <mat-error>{{ m }}</mat-error> }
                  </mat-form-field>
                </div>
              </section>

              <!-- 4. Photo (creation; on edit the photos panel below manages them) -->
              @if (!id()) {
                <section class="ex-panel ex-pad fm-section" aria-labelledby="fm-s4">
                  <header class="fm-head">
                    <span class="fm-step" aria-hidden="true">4</span>
                    <div><h2 id="fm-s4" class="ex-section-title">Photo</h2>
                      <p class="ex-muted">Required to pass the automatic review. Used as the cover.</p></div>
                  </header>
                  <input #photoInput class="fm-file" type="file" accept="image/jpeg,image/png,image/webp"
                         (change)="onPhoto($event)" aria-label="Choose a photo from your computer" />
                  @if (photoPreview(); as src) {
                    <div class="fm-photo">
                      @if (!previewBroken()) {
                        <img [src]="src" alt="Preview of the selected photo" (error)="previewBroken.set(true)" />
                      } @else {
                        <div class="fm-photo-fallback" role="img" aria-label="Preview unavailable"><mat-icon aria-hidden="true">broken_image</mat-icon></div>
                      }
                      <div class="fm-photo-side">
                        <p class="fm-photo-name"><mat-icon aria-hidden="true">image</mat-icon>{{ photoName() }}</p>
                        <p class="ex-muted">{{ photoSize() }}</p>
                        <div class="fm-photo-actions">
                          <button mat-stroked-button type="button" (click)="photoInput.click()" [disabled]="saving()">
                            <mat-icon aria-hidden="true">swap_horiz</mat-icon> Change photo
                          </button>
                          <button mat-button type="button" class="ex-danger" (click)="clearPhoto(photoInput)" [disabled]="saving()">
                            <mat-icon aria-hidden="true">delete_outline</mat-icon> Remove
                          </button>
                        </div>
                      </div>
                    </div>
                  } @else {
                    <div class="ex-drop" [class.ex-drop-over]="dragOver()" [class.ex-drop-error]="!!photoError()" tabindex="0" role="button"
                         aria-label="Choose a photo: drop a file here or press Enter"
                         (click)="photoInput.click()" (keydown.enter)="photoInput.click()" (keydown.space)="$event.preventDefault(); photoInput.click()"
                         (dragover)="onDragOver($event)" (dragleave)="dragOver.set(false)" (drop)="onDrop($event)">
                      <div class="ex-icon-tile ex-tone ex-tone-blue"><mat-icon aria-hidden="true">add_photo_alternate</mat-icon></div>
                      <strong>Choose a photo</strong>
                      <span class="ex-muted">or drag and drop it here</span>
                      <span class="fm-formats">JPG, PNG or WebP · {{ maxMb }} MB maximum</span>
                    </div>
                  }
                  @if (photoError(); as msg) { <p class="fm-error" role="alert"><mat-icon aria-hidden="true">error_outline</mat-icon>{{ msg }}</p> }
                  @if (saving() && photoName()) {
                    <div class="fm-progress" role="status" aria-live="polite">
                      <mat-progress-bar mode="indeterminate" aria-label="Uploading the photo" />
                      <span class="ex-muted">Uploading the photo...</span>
                    </div>
                  }
                </section>
              }

              <div class="ex-panel ex-pad fm-actions">
                <p class="ex-muted fm-actions-note">
                  <mat-icon aria-hidden="true">info</mat-icon>
                  Saved as a draft. Submit it for review from the experience page or "My experiences".
                </p>
                <a mat-button routerLink="/app/experiences/mine">Cancel</a>
                <button mat-flat-button type="submit" class="fm-primary" [disabled]="saving()" [attr.aria-busy]="saving()">
                  @if (saving()) { <mat-spinner diameter="18" aria-hidden="true" /> } @else { <mat-icon aria-hidden="true">save</mat-icon> }
                  {{ saving() ? 'Saving...' : id() ? 'Save changes' : 'Save draft' }}
                </button>
              </div>
            </form>

            @if (id(); as eid) {
              <app-experience-images [experienceId]="eid" />
            }
          </div>

          <!-- 5. Summary: live preview of the card + checklist -->
          <aside class="ex-span-4 fm-side" aria-label="Summary">
            <div class="ex-panel ex-pad">
              <header class="fm-head">
                <span class="fm-step" aria-hidden="true">{{ id() ? 4 : 5 }}</span>
                <div><h2 class="ex-section-title">Summary</h2><p class="ex-muted">Live preview of the card travelers will see.</p></div>
              </header>
              <article class="ex-card fm-preview" aria-label="Card preview">
                <div class="ex-cover">
                  <span class="ex-status ex-status-DRAFT ex-status-float">Draft</span>
                  @if (categoryName()) { <span class="ex-chip">{{ categoryName() }}</span> }
                  @if (photoPreview() && !previewBroken()) { <img [src]="photoPreview()" alt="" /> }
                  @else { <mat-icon aria-hidden="true">landscape</mat-icon> }
                </div>
                <div class="ex-body">
                  <h3 class="ex-card-title" [class.fm-placeholder]="!values().title?.trim()">{{ values().title?.trim() || 'Your title' }}</h3>
                  <p class="ex-loc"><mat-icon aria-hidden="true">place</mat-icon>{{ values().city?.trim() || 'City' }}</p>
                  <div class="ex-meta">
                    <span><mat-icon aria-hidden="true">schedule</mat-icon>{{ values().durationMinutes || '–' }} min</span>
                    <span><mat-icon aria-hidden="true">group</mat-icon>up to {{ values().maxParticipants || '–' }}</span>
                  </div>
                </div>
                <div class="ex-foot">
                  <strong class="ex-price">{{ values().price ? (values().price | currency: 'EUR') : '– €' }}</strong>
                </div>
              </article>
              <ul class="fm-check" aria-label="Checklist">
                @for (item of checklist(); track item.label) {
                  <li [class.fm-done]="item.done">
                    <mat-icon aria-hidden="true">{{ item.done ? 'check_circle' : 'radio_button_unchecked' }}</mat-icon>
                    <span>{{ item.label }}</span><span class="fm-sr">{{ item.done ? '(done)' : '(to do)' }}</span>
                  </li>
                }
              </ul>
            </div>
          </aside>
        </div>
      }
    </div>
  `,
  styles: `
    .fm-col { display: flex; flex-direction: column; gap: 20px; min-width: 0; }
    .fm-form { display: flex; flex-direction: column; gap: 20px; }
    .fm-section { display: flex; flex-direction: column; gap: 10px; }
    .fm-head { display: flex; gap: 14px; align-items: flex-start; margin-bottom: 6px; }
    .fm-head .ex-section-title { margin: 0 0 2px; }
    .fm-step { width: 32px; height: 32px; border-radius: 10px; display: grid; place-items: center; flex-shrink: 0;
      font-weight: 700; font-size: 14px; background: var(--ex-blue-soft); color: var(--ex-blue-ink); }
    .ex-field { width: 100%; }
    .fm-count-ok { color: var(--ex-green-ink); }
    .fm-file { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }

    .ex-drop { display: flex; flex-direction: column; align-items: center; gap: 6px; text-align: center; cursor: pointer;
      padding: 28px 16px; border: 2px dashed #c9d3e6; border-radius: var(--ex-radius); background: #fafbff;
      transition: border-color 0.2s ease, background-color 0.2s ease, transform 0.2s var(--ex-ease); }
    .ex-drop:hover, .ex-drop-over { border-color: var(--ex-blue); background: var(--ex-blue-soft); }
    .ex-drop-over { transform: scale(1.01); }
    .ex-drop-error { border-color: var(--ex-rose); background: var(--ex-rose-soft); }
    .ex-drop strong { color: var(--ex-ink); }
    .fm-formats { font-size: 12px; font-weight: 600; color: var(--ex-slate-ink); background: var(--ex-slate-soft); padding: 3px 10px; border-radius: 999px; }

    .fm-photo { display: flex; gap: 16px; align-items: flex-start; flex-wrap: wrap; animation: exFade 0.25s ease; }
    .fm-photo img, .fm-photo-fallback { width: 260px; max-width: 100%; aspect-ratio: 16 / 9; object-fit: cover;
      border-radius: 14px; border: 1px solid var(--ex-border); }
    .fm-photo-fallback { display: grid; place-items: center; background: var(--ex-cover); color: #7b8aa5; }
    .fm-photo-side { display: flex; flex-direction: column; gap: 6px; flex: 1; min-width: 200px; }
    .fm-photo-name { display: flex; align-items: center; gap: 6px; margin: 0; font-size: 14px; font-weight: 600; color: var(--ex-ink); word-break: break-all; }
    .fm-photo-name .mat-icon { font-size: 18px; width: 18px; height: 18px; color: var(--ex-muted); }
    .fm-photo-actions { display: flex; gap: 8px; flex-wrap: wrap; }
    .fm-photo-actions .mat-mdc-button-base { height: 44px; }
    .fm-error { display: flex; align-items: center; gap: 6px; margin: 0; font-size: 13px; color: var(--ex-rose-ink); animation: exErrorIn 0.2s var(--ex-ease); }
    .fm-error .mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .fm-progress { display: flex; flex-direction: column; gap: 6px; }

    .fm-actions { display: flex; flex-wrap: wrap; align-items: center; justify-content: flex-end; gap: 10px;
      position: sticky; bottom: 12px; z-index: 2; }
    .fm-actions-note { display: flex; align-items: center; gap: 6px; margin-right: auto; flex: 1 1 260px; }
    .fm-actions-note .mat-icon { font-size: 18px; width: 18px; height: 18px; flex-shrink: 0; }
    .fm-actions .mat-mdc-button-base { height: 44px; }
    .fm-primary { min-width: 150px; }
    .fm-primary mat-spinner { display: inline-block; margin-right: 8px; vertical-align: middle; }

    .fm-side { position: sticky; top: 16px; display: flex; flex-direction: column; gap: 16px; }
    .fm-preview { height: auto; margin: 6px 0 16px; pointer-events: none; }
    .fm-placeholder { color: #98a2b3; }
    .fm-check { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; font-size: 14px; color: var(--ex-muted); }
    .fm-check li { display: flex; align-items: center; gap: 8px; transition: color 0.2s ease; }
    .fm-check .mat-icon { font-size: 20px; width: 20px; height: 20px; }
    .fm-check .fm-done { color: var(--ex-ink); }
    .fm-check .fm-done .mat-icon { color: var(--ex-green); }
    .fm-sr { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }

    @media (max-width: 1000px) { .fm-side { position: static; } }
    @media (max-width: 600px) { .fm-actions { position: static; } .fm-actions .mat-mdc-button-base { flex: 1 1 100%; } }
    @media (prefers-reduced-motion: reduce) {
      .ex-drop, .fm-check li { transition: none; } .ex-drop-over { transform: none; }
      .fm-photo, .fm-error { animation: none; }
    }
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
  /** UI only: drag-and-drop highlight, broken preview, readable size of the chosen file. */
  protected readonly dragOver = signal(false);
  protected readonly previewBroken = signal(false);
  protected readonly photoSize = signal('');
  protected readonly maxMb = IMAGE_MAX_BYTES / 1024 / 1024;
  /** Browser-side resize (replaced in unit tests: jsdom has no canvas). */
  resize: (file: File) => Promise<Blob> = (file) => resizeToBlob(file, 1600, 0.85);

  readonly form = this.fb.group({
    title: ['', [Validators.required, minTrimmed(EXPERIENCE_RULES.titleMin), Validators.maxLength(EXPERIENCE_RULES.titleMax)]],
    description: ['', [Validators.required, minTrimmed(EXPERIENCE_RULES.descriptionMin)]],
    city: ['', [Validators.required, Validators.maxLength(EXPERIENCE_RULES.cityMax)]],
    categoryId: ['', Validators.required],
    price: this.fb.control<number | null>(null, [Validators.required, Validators.min(0.01)]),
    durationMinutes: this.fb.control<number | null>(null, [Validators.required, Validators.min(1)]),
    maxParticipants: this.fb.control<number | null>(null, [Validators.required, Validators.min(1)]),
  });

  /** Live values for the card preview, the counters and the checklist (display only). */
  protected readonly values = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  protected readonly titleLength = computed(() => (this.values().title ?? '').trim().length);
  protected readonly descriptionLength = computed(() => (this.values().description ?? '').trim().length);
  protected readonly categoryName = computed(() => this.categories().find((c) => c.id === this.values().categoryId)?.name ?? '');
  protected readonly checklist = computed(() => {
    const v = this.values();
    const r = EXPERIENCE_RULES;
    const items = [
      { label: `Title (${r.titleMin} characters min)`, done: this.titleLength() >= r.titleMin },
      { label: `Description (${r.descriptionMin} characters min)`, done: this.descriptionLength() >= r.descriptionMin },
      { label: 'Category and city', done: !!v.categoryId && !!(v.city ?? '').trim() },
      { label: 'Price, duration and group size', done: Number(v.price) > 0 && Number(v.durationMinutes) >= 1 && Number(v.maxParticipants) >= 1 },
    ];
    if (!this.id()) { items.push({ label: 'A cover photo', done: !!this.photoPreview() }); }
    return items;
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
    this.pickPhoto(file);
  }

  protected onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragOver.set(true);
  }

  /** Dropped file: same checks as the file picker. */
  protected onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragOver.set(false);
    this.pickPhoto(event.dataTransfer?.files?.[0]);
  }

  private pickPhoto(file: File | undefined): void {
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
    this.photoSize.set(file ? `${(file.size / 1024 / 1024).toFixed(1)} MB` : '');
    this.previewBroken.set(false);
    this.photoPreview.set(file ? URL.createObjectURL(file) : null);
  }

  /** After creation: upload the chosen photo as cover, then open the experience. */
  private afterCreate(experienceId: string): void {
    const file = this.photo;
    if (!file) {
      this.saving.set(false);
      this.toast.success('Experience created');
      void this.router.navigate(['/app/experiences', experienceId]);
      return;
    }
    this.resize(file)
      .then((photo) => this.imagesApi.upload(experienceId, photo, true)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: () => {
            this.saving.set(false);
            this.setPhoto(null);
            this.toast.success('Experience created with its photo');
            void this.router.navigate(['/app/experiences', experienceId]);
          },
          error: () => this.photoFailed(experienceId),
        }))
      .catch(() => this.photoFailed(experienceId));
  }

  private photoFailed(experienceId: string): void {
    this.saving.set(false);
    this.toast.error('Experience created, but the photo could not be uploaded. Add it again from Edit.');
    void this.router.navigate(['/app/experiences', experienceId, 'edit']);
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
          void this.router.navigate(['/app/experiences', e.id]);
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

