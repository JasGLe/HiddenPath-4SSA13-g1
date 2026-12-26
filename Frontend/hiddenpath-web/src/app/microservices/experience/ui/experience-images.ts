import { Component, inject, input, OnDestroy, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { ToastService } from '@shared/ui/toast.service';
import { ExperienceImagesApi } from '../data-access/images.api';
import { ExperienceImage } from '../data-access/models';

/** Accepted photo types and maximum size of the original file. */
export const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
export const IMAGE_MAX_BYTES = 5 * 1024 * 1024;

/** Returns an error message, or null when the file can be uploaded. */
export function checkImageFile(file: File): string | null {
  if (!IMAGE_TYPES.includes(file.type)) {
    return 'Unsupported format: choose a JPG, PNG or WebP photo.';
  }
  if (file.size > IMAGE_MAX_BYTES) {
    return `This photo is too large (${(file.size / 1024 / 1024).toFixed(1)} MB). Maximum size: 5 MB.`;
  }
  return null;
}

/**
 * Photos of one experience, uploaded from the computer only.
 * The photo is resized in the browser (max 1600 px) and sent to POST /api/experiences/:id/images
 * as a data URL; the backend stores it and returns it as the image url.
 */
@Component({
  selector: 'app-experience-images',
  imports: [FormsModule, MatButtonModule, MatCheckboxModule, MatIconModule, MatProgressBarModule],
  template: `
    <section class="ex-panel ex-pad" aria-labelledby="img-title">
      <header class="img-head">
        <div class="ex-icon-tile ex-tone ex-tone-blue"><mat-icon aria-hidden="true">photo_library</mat-icon></div>
        <div><h2 id="img-title" class="ex-section-title">Photos</h2>
          <p class="ex-muted">At least one photo is required to pass the automatic review. The cover is shown on the cards.</p></div>
      </header>

      <input #fileInput class="img-file" type="file" accept="image/jpeg,image/png,image/webp"
             (change)="onFile($event)" aria-label="Choose a photo from your computer" />

      @if (preview(); as src) {
        <div class="img-preview">
          <img [src]="src" alt="Preview of the selected photo" />
          <div class="img-preview-side">
            <p class="img-name">{{ fileName() }}</p>
            <mat-checkbox [(ngModel)]="cover">Use as cover</mat-checkbox>
            <div class="img-preview-actions">
              <button mat-button type="button" (click)="cancel(fileInput)" [disabled]="uploading()">Cancel</button>
              <button mat-flat-button type="button" (click)="upload(fileInput)" [disabled]="uploading()" [attr.aria-busy]="uploading()">
                <mat-icon>cloud_upload</mat-icon> {{ uploading() ? 'Uploading...' : 'Upload' }}
              </button>
            </div>
          </div>
        </div>
      } @else {
        <div class="img-drop" [class.img-drop-over]="dragOver()" tabindex="0" role="button"
             aria-label="Choose a photo: drop a file here or press Enter"
             (click)="fileInput.click()" (keydown.enter)="fileInput.click()" (keydown.space)="$event.preventDefault(); fileInput.click()"
             (dragover)="$event.preventDefault(); dragOver.set(true)" (dragleave)="dragOver.set(false)" (drop)="onDrop($event)">
          <mat-icon aria-hidden="true">add_photo_alternate</mat-icon>
          <strong>Choose a photo</strong>
          <span class="ex-muted">or drag and drop it here · JPG, PNG or WebP, 5 MB maximum</span>
        </div>
      }
      @if (uploading()) { <mat-progress-bar class="img-progress" mode="indeterminate" aria-label="Uploading the photo" /> }
      @if (fileError(); as msg) {
        <p class="img-error" role="alert"><mat-icon aria-hidden="true">error_outline</mat-icon>{{ msg }}</p>
      }

      @if (images().length === 0) {
        <p class="img-none"><mat-icon aria-hidden="true">image_not_supported</mat-icon> No photo yet.</p>
      }
      <div class="img-grid">
        @for (img of images(); track img.id) {
          <figure class="img-card" [class.img-card-cover]="img.cover">
            @if (!broken().has(img.id)) {
              <img [src]="img.url" [alt]="img.cover ? 'Cover photo' : 'Experience photo'" loading="lazy" (error)="onBroken(img.id)" />
            } @else {
              <div class="img-fallback" role="img" aria-label="Photo unavailable"><mat-icon aria-hidden="true">broken_image</mat-icon></div>
            }
            <figcaption>
              @if (img.cover) {
                <span class="img-badge"><mat-icon aria-hidden="true">star</mat-icon> Cover</span>
              } @else {
                <button mat-button type="button" (click)="makeCover(img)">Set as cover</button>
              }
              <button mat-icon-button type="button" class="ex-danger" aria-label="Delete photo" (click)="remove(img)">
                <mat-icon>delete_outline</mat-icon>
              </button>
            </figcaption>
          </figure>
        }
      </div>
    </section>
  `,
  styles: `
    :host { display: block; }
    .img-head { display: flex; gap: 14px; align-items: flex-start; margin-bottom: 14px; }
    .img-head .ex-section-title { margin: 0 0 2px; }
    .img-file { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }
    .img-drop { display: flex; flex-direction: column; align-items: center; gap: 4px; text-align: center; cursor: pointer;
      padding: 22px 16px; border: 2px dashed #c9d3e6; border-radius: var(--ex-radius); background: #fafbff; color: var(--ex-blue);
      transition: border-color 0.2s ease, background-color 0.2s ease; }
    .img-drop:hover, .img-drop-over { border-color: var(--ex-blue); background: var(--ex-blue-soft); }
    .img-drop:focus-visible { outline: 3px solid color-mix(in srgb, var(--ex-blue) 55%, transparent); outline-offset: 2px; }
    .img-drop strong { color: var(--ex-ink); }
    .img-preview { display: flex; gap: 16px; align-items: flex-start; flex-wrap: wrap; animation: exFade 0.25s ease; }
    .img-preview img { width: 240px; max-width: 100%; aspect-ratio: 16 / 9; object-fit: cover; border-radius: 14px; border: 1px solid var(--ex-border); }
    .img-preview-side { display: flex; flex-direction: column; gap: 8px; flex: 1; min-width: 200px; }
    .img-name { margin: 0; font-size: 14px; font-weight: 600; color: var(--ex-ink); word-break: break-all; }
    .img-preview-actions { display: flex; gap: 8px; flex-wrap: wrap; }
    .img-preview-actions .mat-mdc-button-base { height: 44px; }
    .img-progress { margin-top: 10px; }
    .img-error { display: flex; align-items: center; gap: 6px; margin: 8px 0 0; font-size: 13px; color: var(--ex-rose-ink); animation: exErrorIn 0.2s ease; }
    .img-error .mat-icon, .img-none .mat-icon, .img-badge .mat-icon { font-size: 16px; width: 16px; height: 16px; }
    .img-none { display: flex; align-items: center; gap: 6px; margin: 12px 0 0; font-size: 13px; color: var(--ex-amber-ink); }
    .img-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(180px, 100%), 1fr)); gap: 12px; margin-top: 14px; }
    .img-card { margin: 0; border: 1px solid var(--ex-border); border-radius: 14px; overflow: hidden; background: var(--ex-card);
      transition: transform 0.22s ease, box-shadow 0.22s ease; }
    .img-card:hover { transform: translateY(-2px); box-shadow: var(--ex-shadow-hover); }
    .img-card-cover { border-color: var(--ex-blue); box-shadow: 0 0 0 2px var(--ex-blue-soft); }
    .img-card img, .img-fallback { display: block; width: 100%; aspect-ratio: 16 / 9; object-fit: cover; }
    .img-fallback { display: grid; place-items: center; background: var(--ex-cover); color: #7b8aa5; }
    .img-card figcaption { display: flex; align-items: center; justify-content: space-between; padding: 4px 4px 4px 10px; min-height: 48px; }
    .img-badge { display: inline-flex; align-items: center; gap: 4px; font-size: 12px; font-weight: 600; padding: 3px 10px;
      border-radius: 999px; background: var(--ex-blue-soft); color: var(--ex-blue-ink); }
    @media (prefers-reduced-motion: reduce) {
      .img-drop, .img-card { transition: none; } .img-card:hover { transform: none; }
      .img-preview, .img-error { animation: none; }
    }
  `,
})
export class ExperienceImagesComponent implements OnInit, OnDestroy {
  readonly experienceId = input.required<string>();

  private readonly api = inject(ExperienceImagesApi);
  private readonly toast = inject(ToastService);

  protected readonly images = signal<ExperienceImage[]>([]);
  protected readonly preview = signal<string | null>(null);
  protected readonly fileName = signal('');
  protected readonly fileError = signal<string | null>(null);
  protected readonly uploading = signal(false);
  /** UI only: drag-and-drop highlight and photos whose file could not be displayed. */
  protected readonly dragOver = signal(false);
  protected readonly broken = signal<ReadonlySet<string>>(new Set());
  protected cover = false;
  private file: File | null = null;

  ngOnInit(): void {
    this.reload();
  }

  ngOnDestroy(): void {
    this.clearPreview();
  }

  private reload(): void {
    this.api.list(this.experienceId()).subscribe({ next: (list) => this.images.set(list) });
  }

  protected onFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (!this.take(input.files?.[0])) { input.value = ''; }
  }

  /** Dropped file: same checks as the file picker. */
  protected onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragOver.set(false);
    this.take(event.dataTransfer?.files?.[0]);
  }

  protected onBroken(id: string): void {
    this.broken.update((set) => new Set(set).add(id));
  }

  /** Checks the file and shows its preview; false when it is refused. */
  private take(file: File | undefined): boolean {
    this.fileError.set(null);
    if (!file) { return false; }
    const error = checkImageFile(file);
    if (error) {
      this.fileError.set(error);
      return false;
    }
    this.clearPreview();
    this.file = file;
    this.fileName.set(file.name);
    this.cover = this.images().length === 0;
    this.preview.set(URL.createObjectURL(file));
    return true;
  }

  protected cancel(input: HTMLInputElement): void {
    this.clearPreview();
    input.value = '';
  }

  protected async upload(input: HTMLInputElement): Promise<void> {
    if (!this.file) { return; }
    this.uploading.set(true);
    let photo: Blob;
    try {
      photo = await resizeToBlob(this.file, 1600, 0.85);
    } catch {
      this.uploading.set(false);
      this.fileError.set('This photo could not be read. Try another file.');
      return;
    }
    this.api.upload(this.experienceId(), photo, this.cover).subscribe({
      next: () => {
        this.uploading.set(false);
        this.cancel(input);
        this.toast.success('Photo uploaded');
        this.reload();
      },
      error: () => {
        this.uploading.set(false);
        this.fileError.set('The photo could not be uploaded. Please try again.');
      },
    });
  }

  protected makeCover(img: ExperienceImage): void {
    this.api.update(this.experienceId(), img.id, { url: img.url, cover: true }).subscribe(() => {
      this.toast.success('Cover updated');
      this.reload();
    });
  }

  protected remove(img: ExperienceImage): void {
    this.api.delete(this.experienceId(), img.id).subscribe(() => {
      this.toast.success('Photo deleted');
      this.reload();
    });
  }

  private clearPreview(): void {
    const src = this.preview();
    if (src) { URL.revokeObjectURL(src); }
    this.preview.set(null);
    this.fileName.set('');
    this.file = null;
  }
}

/** Same resize as resizeToDataUrl, returned as a JPEG file for the multipart upload. */
export function resizeToBlob(file: File, maxSize: number, quality: number): Promise<Blob> {
  return resizeToDataUrl(file, maxSize, quality).then((dataUrl) => {
    const binary = atob(dataUrl.substring(dataUrl.indexOf(',') + 1));
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i++) { bytes[i] = binary.charCodeAt(i); }
    return new File([bytes], file.name.replace(/\.[^.]+$/, '') + '.jpg', { type: 'image/jpeg' });
  });
}

/** Draws the photo on a canvas (max side = maxSize px) and returns a JPEG data URL. */
export function resizeToDataUrl(file: File, maxSize: number, quality: number): Promise<string> {
  return new Promise((resolve, reject) => {
    const src = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => {
      const scale = Math.min(1, maxSize / Math.max(img.width, img.height));
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(img.width * scale);
      canvas.height = Math.round(img.height * scale);
      const ctx = canvas.getContext('2d');
      URL.revokeObjectURL(src);
      if (!ctx) { reject(new Error('canvas unavailable')); return; }
      ctx.fillStyle = '#ffffff';
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
      resolve(canvas.toDataURL('image/jpeg', quality));
    };
    img.onerror = () => { URL.revokeObjectURL(src); reject(new Error('unreadable image')); };
    img.src = src;
  });
}
