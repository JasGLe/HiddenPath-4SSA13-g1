import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ToastService } from '@shared/ui/toast.service';
import { ReportsApi } from '../data-access/reports.api';
import { ReportTargetType } from '../data-access/models';
import { REPORT_REASONS } from '../data-access/levels';

export interface ReportDialogData {
  targetType: ReportTargetType;
  targetId: string;
  /** e.g. the user's name or the review's first words */
  subject: string;
}

/** POST /api/reports. Open with MatDialog.open(ReportDialog, { data }). */
@Component({
  selector: 'app-report-dialog',
  imports: [MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, ReactiveFormsModule],
  template: `
    <h2 mat-dialog-title>Report {{ data.targetType === 'USER' ? 'user' : 'review' }}</h2>
    <form [formGroup]="form" (ngSubmit)="send()">
      <mat-dialog-content>
        <p class="muted">{{ data.subject }}</p>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Reason</mat-label>
          <mat-select formControlName="reason">
            @for (r of reasons; track r) { <mat-option [value]="r">{{ r }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field appearance="outline" class="full">
          <mat-label>Details (optional)</mat-label>
          <textarea matInput rows="4" formControlName="description" maxlength="2000"></textarea>
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancel</button>
        <button mat-flat-button type="submit" [disabled]="form.invalid || saving()">Send report</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `.full { width: 100%; } mat-dialog-content { min-width: min(420px, 80vw); }`,
})
export class ReportDialog {
  protected readonly data = inject<ReportDialogData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<ReportDialog>);
  private readonly api = inject(ReportsApi);
  private readonly toast = inject(ToastService);
  protected readonly reasons = REPORT_REASONS;
  protected readonly saving = signal(false);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    reason: ['', Validators.required],
    description: [''],
  });

  send(): void {
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.api.create({ targetType: this.data.targetType, targetId: this.data.targetId, reason: v.reason, description: v.description || null })
      .subscribe({
        next: (r) => { this.toast.success('Report sent. An admin will review it.'); this.ref.close(r); },
        error: () => this.saving.set(false),
      });
  }
}
