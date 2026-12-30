import { Component, input } from '@angular/core';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

/** Fields of a guide application; the parent owns the FormGroup (see guideApplicationForm()). */
@Component({
  selector: 'app-guide-application-form',
  imports: [ReactiveFormsModule, MatFormFieldModule, MatInputModule],
  template: `
    <div [formGroup]="form()" class="form">
      <mat-form-field appearance="outline"><mat-label>City where you guide</mat-label><input matInput formControlName="city" maxlength="100"><mat-error>Enter the city where you guide</mat-error></mat-form-field>
      <mat-form-field appearance="outline"><mat-label>Languages you speak</mat-label><input matInput formControlName="languages" maxlength="200" placeholder="Arabic, French, English"><mat-error>Enter at least one language</mat-error></mat-form-field>
      <mat-form-field appearance="outline" class="wide">
        <mat-label>Why do you want to guide?</mat-label>
        <textarea matInput rows="6" formControlName="motivation" maxlength="2000"></textarea>
        <mat-hint>The places you know, your experience, what travelers will discover with you.</mat-hint>
        <mat-hint align="end">{{ form().value.motivation?.length ?? 0 }} / 2000</mat-hint>
        <mat-error>Tell us why you want to guide</mat-error>
      </mat-form-field>
    </div>
  `,
  styles: `
    .form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 16px; }
    .wide { grid-column: 1 / -1; } .mat-mdc-form-field-hint-end { white-space: nowrap; }
    @media (max-width: 600px) { .form { grid-template-columns: 1fr; } }
  `,
})
export class GuideApplicationForm {
  readonly form = input.required<FormGroup>();
}
