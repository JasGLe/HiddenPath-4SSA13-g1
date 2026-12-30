import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ToastService } from '@shared/ui/toast.service';
import { ReviewsApi } from '../data-access/reviews.api';
import { ReviewableExperience } from '../data-access/models';
import { StarInput } from './star-input';

/** POST /api/reviews for one reviewable experience. Closes with the created review. */
@Component({
  selector: 'app-review-dialog',
  imports: [MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, FormsModule, StarInput],
  template: `
    <h2 mat-dialog-title>Review: {{ exp.title }}</h2>
    <mat-dialog-content class="body">
      <p class="muted">{{ exp.city }} · booked {{ exp.bookingDate }}</p>
      <app-star-input [(value)]="rating" />
      <div class="details">
        <span class="muted">More detail (optional)</span>
        <div><span>Communication</span><app-star-input label="Communication" [optional]="true" [(value)]="communication" /></div>
        <div><span>Safety</span><app-star-input label="Safety" [optional]="true" [(value)]="safety" /></div>
        <div><span>Authenticity</span><app-star-input label="Authenticity" [optional]="true" [(value)]="authenticity" /></div>
      </div>
      <mat-form-field appearance="outline">
        <mat-label>Comment (optional)</mat-label>
        <textarea matInput rows="4" maxlength="2000" [(ngModel)]="comment"></textarea>
        <mat-hint align="end">{{ comment.length }} / 2000</mat-hint>
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Cancel</button>
      <button mat-flat-button [disabled]="saving()" (click)="publish()">Publish review</button>
    </mat-dialog-actions>
  `,
  styles: `.body { display: flex; flex-direction: column; gap: 16px; min-width: min(440px, 80vw); }
    .details { display: flex; flex-direction: column; gap: 8px; }
    .details div { display: flex; align-items: center; justify-content: space-between; gap: 12px; }`,
})
export class ReviewDialog {
  protected readonly exp = inject<ReviewableExperience>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<ReviewDialog>);
  private readonly api = inject(ReviewsApi);
  private readonly toast = inject(ToastService);
  protected readonly rating = signal(5);
  protected readonly communication = signal(0);
  protected readonly safety = signal(0);
  protected readonly authenticity = signal(0);
  protected comment = '';
  protected readonly saving = signal(false);

  publish(): void {
    this.saving.set(true);
    this.api.create({
      experienceId: this.exp.experienceId, guideId: this.exp.guideId, rating: this.rating(), comment: this.comment.trim() || null,
      communicationRating: this.communication() || null, safetyRating: this.safety() || null, authenticityRating: this.authenticity() || null,
    })
      .subscribe({
        next: (r) => { this.toast.success('Review published. Thanks!'); this.ref.close(r); },
        error: () => this.saving.set(false),
      });
  }
}
