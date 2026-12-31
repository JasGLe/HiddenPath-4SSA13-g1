import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { StatusChip } from '@shared/ui/status-chip';
import { ToastService } from '@shared/ui/toast.service';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { ReportsApi } from '../data-access/reports.api';
import { ReviewsApi } from '../data-access/reviews.api';
import { UsersApi } from '../data-access/users.api';
import { Report, ReportStatus, User } from '../data-access/models';
import { reportStatusTone } from '../data-access/levels';

/** PATCH /api/reports/{id} {status, adminNote}; for a REVIEW report the admin can also delete the review. */
@Component({
  selector: 'app-report-decision',
  imports: [DatePipe, RouterLink, FormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, StatusChip],
  template: `
    <h2 mat-dialog-title>Report on a {{ r.targetType === 'USER' ? 'user' : 'review' }}</h2>
    <mat-dialog-content class="body">
      <div class="line"><app-status-chip [value]="r.status" [tone]="tone(r.status)" /><span class="muted">{{ r.createdAt | date: 'medium' }}</span></div>
      <div><b>Reason:</b> {{ r.reason }}</div>
      @if (r.description) { <div>{{ r.description }}</div> }
      <div class="target">
        <div class="muted">Reported {{ r.targetType === 'USER' ? 'user' : 'review' }}</div>
        @if (r.targetType === 'USER') {
          @if (target(); as u) {
            <a [routerLink]="['/admin/reputation/users', u.id]" mat-dialog-close>{{ u.firstName }} {{ u.lastName }}</a> · {{ u.email }} · {{ u.status }}
          } @else { <code>{{ r.targetId }}</code> }
        } @else {
          <code>{{ r.targetId }}</code>
          <div><button mat-stroked-button class="danger" (click)="deleteReview()" [disabled]="busy()">Delete this review</button></div>
        }
      </div>
      <div class="muted">Reporter: <a [routerLink]="['/admin/reputation/users', r.reporterId]" mat-dialog-close>open profile</a></div>
      @if (r.adminNote) { <div class="muted">Previous note: {{ r.adminNote }}</div> }
      <mat-form-field appearance="outline">
        <mat-label>Admin note (optional)</mat-label>
        <textarea matInput rows="3" maxlength="1000" [(ngModel)]="note"></textarea>
      </mat-form-field>
      @if (r.targetType === 'USER') {
        <p class="muted">Confirmed reports from 3 different people within 90 days suspend the account automatically.</p>
      } @else {
        <p class="muted">Confirming hides this review and recomputes the guide's trust level. Rejecting the report later shows it again.</p>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Close</button>
      @if (r.status === 'PENDING') { <button mat-stroked-button (click)="decide('IN_REVIEW')" [disabled]="busy()">Start review</button> }
      <button mat-stroked-button (click)="decide('REJECTED')" [disabled]="busy()">Reject</button>
      <button mat-flat-button (click)="decide('RESOLVED')" [disabled]="busy()">Confirm report</button>
    </mat-dialog-actions>
  `,
  styles: `
    .body { display: flex; flex-direction: column; gap: 10px; min-width: min(480px, 80vw); }
    .line { display: flex; gap: 10px; align-items: center; }
    .target { padding: 12px; border-radius: 8px; background: var(--mat-sys-surface-container); display: flex; flex-direction: column; gap: 6px; }
    .danger { color: var(--mat-sys-error); }
  `,
})
export class ReportDecisionDialog {
  protected readonly r = inject<Report>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<ReportDecisionDialog>);
  private readonly reports = inject(ReportsApi);
  private readonly reviews = inject(ReviewsApi);
  private readonly toast = inject(ToastService);
  private readonly confirm = inject(ConfirmService);
  protected readonly tone = reportStatusTone;
  protected readonly target = signal<User | null>(null);
  protected readonly busy = signal(false);
  protected note = '';

  constructor() {
    if (this.r.targetType === 'USER') inject(UsersApi).getById(this.r.targetId).subscribe({ next: (u) => this.target.set(u), error: () => undefined }); // the id is shown instead
  }

  decide(status: ReportStatus): void {
    this.busy.set(true);
    this.reports.update(this.r.id, { status, adminNote: this.note.trim() || null }).subscribe({
      next: (updated) => { this.toast.success(`Report ${status === 'RESOLVED' ? 'confirmed' : status.toLowerCase().replace('_', ' ')}`); this.ref.close(updated); },
      error: () => this.busy.set(false),
    });
  }

  async deleteReview(): Promise<void> {
    if (!(await this.confirm.ask({ title: 'Delete this review?', message: 'The guide\'s reputation will be recomputed.', confirmLabel: 'Delete', danger: true }))) return;
    this.busy.set(true);
    this.reviews.delete(this.r.targetId).subscribe({
      next: () => { this.busy.set(false); this.toast.success('Review deleted. You can now confirm the report.'); },
      error: () => this.busy.set(false),
    });
  }
}
