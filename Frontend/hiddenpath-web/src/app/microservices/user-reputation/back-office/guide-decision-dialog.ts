import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ToastService } from '@shared/ui/toast.service';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { GuideApplication } from '../data-access/models';

export interface GuideDecisionData {
  application: GuideApplication;
  decision: 'APPROVED' | 'REJECTED';
}

@Component({
  selector: 'app-guide-decision',
  imports: [FormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>{{ approve ? 'Approve' : 'Reject' }} {{ data.application.applicantName }}?</h2>
    <mat-dialog-content class="body">
      <p>{{ approve ? 'They get the guide role and a notification. They can create experiences right away.'
                    : 'They get a notification with your note and can apply again later.' }}</p>
      <mat-form-field appearance="outline">
        <mat-label>Note to the applicant {{ approve ? '(optional)' : '' }}</mat-label>
        <textarea matInput rows="3" maxlength="1000" [(ngModel)]="note"></textarea>
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Cancel</button>
      <button mat-flat-button (click)="send()" [disabled]="busy() || (!approve && !note.trim())">{{ approve ? 'Approve' : 'Reject' }}</button>
    </mat-dialog-actions>
  `,
  styles: `.body { display: flex; flex-direction: column; gap: 12px; min-width: min(440px, 80vw); }`,
})
export class GuideDecisionDialog {
  protected readonly data = inject<GuideDecisionData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<GuideDecisionDialog>);
  private readonly api = inject(GuideApplicationsApi);
  private readonly toast = inject(ToastService);
  protected readonly approve = this.data.decision === 'APPROVED';
  protected readonly busy = signal(false);
  protected note = '';

  send(): void {
    this.busy.set(true);
    this.api.decide(this.data.application.id, this.data.decision, this.note.trim() || null).subscribe({
      next: () => { this.toast.success(this.approve ? 'Approved: guide role given' : 'Application rejected'); this.ref.close(true); },
      error: () => this.busy.set(false),
    });
  }
}
