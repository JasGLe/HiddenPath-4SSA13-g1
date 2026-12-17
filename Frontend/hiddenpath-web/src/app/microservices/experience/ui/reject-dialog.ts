import { Component, inject } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

/** Asks the admin for a rejection reason. Closes with the reason (string) or undefined. */
@Component({
  selector: 'app-reject-dialog',
  imports: [ReactiveFormsModule, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>Reject experience</h2>
    <mat-dialog-content>
      <p>{{ data.title }}</p>
      <mat-form-field class="full">
        <mat-label>Reason</mat-label>
        <textarea matInput rows="4" [formControl]="reason"></textarea>
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Cancel</button>
      <button mat-flat-button [disabled]="reason.invalid" [mat-dialog-close]="reason.value.trim()">Reject</button>
    </mat-dialog-actions>
  `,
  styles: `.full { width: 100%; min-width: 320px; }`,
})
export class RejectDialog {
  protected readonly data = inject<{ title: string }>(MAT_DIALOG_DATA);
  protected readonly reason = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.minLength(3)],
  });
}