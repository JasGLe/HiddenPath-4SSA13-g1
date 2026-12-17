import { Component, inject, input, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { ToastService } from '@shared/ui/toast.service';
import { ExperienceImagesApi } from '../data-access/images.api';
import { ExperienceImage } from '../data-access/models';

/** Images of one experience: GET / POST / PUT / DELETE /api/experiences/:id/images. */
@Component({
  selector: 'app-experience-images',
  imports: [FormsModule, MatButtonModule, MatCheckboxModule, MatFormFieldModule, MatIconModule, MatInputModule],
  template: `
    <section class="ex-panel ex-pad">
      <h2 class="ex-section-title">Images</h2>
      <div class="img-add">
        <mat-form-field class="img-url">
          <mat-label>Image URL</mat-label>
          <input matInput [(ngModel)]="url" placeholder="https://..." />
        </mat-form-field>
        <mat-checkbox [(ngModel)]="cover">Cover</mat-checkbox>
        <button mat-flat-button type="button" (click)="add()" [disabled]="!url.trim()">Add</button>
      </div>

      @if (images().length === 0) {
        <p class="ex-muted">No image yet.</p>
      }
      <div class="img-grid">
        @for (img of images(); track img.id) {
          <figure class="img-card">
            <img [src]="img.url" alt="Experience image" />
            <figcaption>
              @if (img.cover) {
                <span class="img-badge">Cover</span>
              } @else {
                <button mat-button type="button" (click)="makeCover(img)">Set as cover</button>
              }
              <button mat-icon-button type="button" aria-label="Delete image" (click)="remove(img)">
                <mat-icon>delete</mat-icon>
              </button>
            </figcaption>
          </figure>
        }
      </div>
    </section>
  `,
  styles: `
    .img-add { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }
    .img-url { flex: 1; min-width: 240px; }
    .img-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 12px; margin-top: 12px; }
    .img-card { margin: 0; border: 1px solid #e5e7eb; border-radius: 12px; overflow: hidden; }
    .img-card img { display: block; width: 100%; height: 120px; object-fit: cover; }
    .img-card figcaption { display: flex; align-items: center; justify-content: space-between; padding: 4px 8px; }
    .img-badge { font-size: 12px; font-weight: 600; color: #3b5bdb; }
  `,
})
export class ExperienceImagesComponent implements OnInit {
  readonly experienceId = input.required<string>();

  private readonly api = inject(ExperienceImagesApi);
  private readonly toast = inject(ToastService);

  protected readonly images = signal<ExperienceImage[]>([]);
  protected url = '';
  protected cover = false;

  ngOnInit(): void {
    this.reload();
  }

  private reload(): void {
    this.api.list(this.experienceId()).subscribe({ next: (list) => this.images.set(list) });
  }

  protected add(): void {
    const url = this.url.trim();
    if (!url) { return; }
    this.api.create(this.experienceId(), { url, cover: this.cover }).subscribe(() => {
      this.url = '';
      this.cover = false;
      this.toast.success('Image added');
      this.reload();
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
      this.toast.success('Image deleted');
      this.reload();
    });
  }
}