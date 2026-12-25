import { Component, inject, input, OnDestroy, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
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
  imports: [FormsModule, MatButtonModule, MatCheckboxModule, MatIconModule],
  template: `
    <section class="ex-panel ex-pad" aria-labelledby="img-title">
      <h2 id="img-title" class="ex-section-title">Photos</h2>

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
        <div class="img-pick">
          <button mat-stroked-button type="button" (click)="fileInput.click()">
            <mat-icon>add_photo_alternate</mat-icon> Choose a photo
          </button>
          <span class="ex-muted">JPG, PNG or WebP, 5 MB maximum.</span>
        </div>
      }
      @if (fileError(); as msg) {
        <p class="img-error" role="alert">{{ msg }}</p>
      }

      @if (images().length === 0) {
        <p class="ex-muted">No photo yet. At least one photo is required to pass the automatic review.</p>
      }
      <div class="img-grid">
        @for (img of images(); track img.id) {
          <figure class="img-card">
            <img [src]="img.url" alt="Experience photo" />
            <figcaption>
              @if (img.cover) {
                <span class="img-badge">Cover</span>
              } @else {
                <button mat-button type="button" (click)="makeCover(img)">Set as cover</button>
              }
              <button mat-icon-button type="button" aria-label="Delete photo" (click)="remove(img)">
                <mat-icon>delete</mat-icon>
              </button>
            </figcaption>
          </figure>
        }
      </div>
    </section>
  `,
  styles: `
    .img-file { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }
    .img-pick { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }
    .img-preview { display: flex; gap: 16px; align-items: flex-start; flex-wrap: wrap; }
    .img-preview img { width: 240px; max-width: 100%; aspect-ratio: 16 / 9; object-fit: cover; border-radius: 12px; border: 1px solid #e5e7eb; }
    .img-preview-side { display: flex; flex-direction: column; gap: 8px; flex: 1; min-width: 200px; }
    .img-name { margin: 0; font-size: 13px; word-break: break-all; }
    .img-preview-actions { display: flex; gap: 8px; }
    .img-error { margin: 8px 0 0; font-size: 13px; color: var(--mat-sys-error, #b3261e); }
    .img-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 12px; margin-top: 12px; }
    .img-card { margin: 0; border: 1px solid #e5e7eb; border-radius: 12px; overflow: hidden; }
    .img-card img { display: block; width: 100%; aspect-ratio: 16 / 9; object-fit: cover; }
    .img-card figcaption { display: flex; align-items: center; justify-content: space-between; padding: 4px 8px; }
    .img-badge { font-size: 12px; font-weight: 600; color: #3b5bdb; }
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
    const file = input.files?.[0];
    this.fileError.set(null);
    if (!file) { return; }
    const error = checkImageFile(file);
    if (error) {
      this.fileError.set(error);
      input.value = '';
      return;
    }
    this.clearPreview();
    this.file = file;
    this.fileName.set(file.name);
    this.cover = this.images().length === 0;
    this.preview.set(URL.createObjectURL(file));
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
