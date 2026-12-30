import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { GuideApi } from '../data-access/guide.api';
import { SlotStatus } from '../data-access/models';
import { ToastService } from '@shared/ui/toast.service';

@Component({
  selector: 'app-guide-availability',
  standalone: true,
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule],
  template: `
    <main class="guide-page">
      <a routerLink="/app/guides" class="back-link">← Back to dashboard</a>
      <header>
        <span>GUIDE SPACE</span>
        <h1>Availability management</h1>
        <p>Add a time slot and define whether you are available or blocked.</p>
      </header>

      <section class="panel">
        <h2><mat-icon>calendar_month</mat-icon> Add availability slot</h2>
        <form [formGroup]="form" (ngSubmit)="submit()">
          <mat-form-field appearance="outline">
            <mat-label>Guide ID</mat-label>
            <input matInput type="number" formControlName="guideId" min="1" required />
          </mat-form-field>

          <mat-form-field appearance="outline">
            <mat-label>Start date and time</mat-label>
            <input matInput type="datetime-local" formControlName="startDateTime" required />
          </mat-form-field>

          <mat-form-field appearance="outline">
            <mat-label>End date and time</mat-label>
            <input matInput type="datetime-local" formControlName="endDateTime" required />
          </mat-form-field>

          <mat-form-field appearance="outline">
            <mat-label>Status</mat-label>
            <mat-select formControlName="status">
              <mat-option value="AVAILABLE">Available</mat-option>
              <mat-option value="BLOCKED">Blocked</mat-option>
            </mat-select>
          </mat-form-field>

          @if (formError()) {
            <p class="error">{{ formError() }}</p>
          }

          <button mat-flat-button type="submit" [disabled]="saving()">
            <mat-icon>add</mat-icon>
            {{ saving() ? 'Saving...' : 'Add slot' }}
          </button>
        </form>
      </section>

      <section class="panel check-panel">
        <h2><mat-icon>search</mat-icon> Check availability</h2>
        <form [formGroup]="checkForm" (ngSubmit)="check()">
          <mat-form-field appearance="outline">
            <mat-label>Guide ID</mat-label>
            <input matInput type="number" formControlName="guideId" min="1" required />
          </mat-form-field>
          <mat-form-field appearance="outline">
            <mat-label>Requested start</mat-label>
            <input matInput type="datetime-local" formControlName="start" required />
          </mat-form-field>
          <mat-form-field appearance="outline">
            <mat-label>Requested end</mat-label>
            <input matInput type="datetime-local" formControlName="end" required />
          </mat-form-field>
          <button mat-stroked-button type="submit" [disabled]="checking()">Check</button>
        </form>

        @if (availability() !== null) {
          <p class="result" [class.available]="availability()">
            {{ availability() ? 'Guide is available for this period.' : 'Guide is not available for this period.' }}
          </p>
        }
      </section>
    </main>
  `,
  styles: `
    .guide-page { max-width: 900px; margin: auto; padding: 28px; color: #172b4d; }
    .back-link { color: #167d78; text-decoration: none; }
    header { margin: 28px 0; }
    header span { color: #168f85; font-size: 12px; font-weight: 700; letter-spacing: 2px; }
    h1 { font-size: 34px; margin: 10px 0; }
    header p { color: #64748b; }
    .panel { padding: 26px; margin-bottom: 22px; border: 1px solid #e2e8f0; border-radius: 18px; background: white; }
    h2 { display: flex; align-items: center; gap: 10px; font-size: 20px; }
    h2 mat-icon { color: #19a995; }
    form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
    form button { justify-self: start; }
    .error { grid-column: 1 / -1; color: #b42318; }
    .result { padding: 12px; border-radius: 10px; background: #fff1f0; color: #b42318; }
    .result.available { background: #e8f7ef; color: #167d46; }
    @media (max-width: 650px) { .guide-page { padding: 16px; } form { grid-template-columns: 1fr; } .panel { padding: 18px; } }
  `,
})
export class GuideAvailabilityPage {
  private readonly api = inject(GuideApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly toast = inject(ToastService);

  protected readonly saving = signal(false);
  protected readonly checking = signal(false);
  protected readonly availability = signal<boolean | null>(null);
  protected readonly formError = signal('');

  protected readonly form = this.fb.group({
    guideId: [0, [Validators.required, Validators.min(1)]],
    startDateTime: ['', Validators.required],
    endDateTime: ['', Validators.required],
    status: ['AVAILABLE' as SlotStatus, Validators.required],
  });

  protected readonly checkForm = this.fb.group({
    guideId: [0, [Validators.required, Validators.min(1)]],
    start: ['', Validators.required],
    end: ['', Validators.required],
  });

  protected submit(): void {
    if (this.form.invalid || this.saving()) {
      this.form.markAllAsTouched();
      return;
    }

    const value = this.form.getRawValue();
    if (value.endDateTime <= value.startDateTime) {
      this.formError.set('End date must be after start date.');
      return;
    }

    this.formError.set('');
    this.saving.set(true);
    this.api.addAvailabilitySlot(value.guideId, {
      startDateTime: value.startDateTime,
      endDateTime: value.endDateTime,
      status: value.status,
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.saving.set(false);
        this.toast.success('Availability slot added.');
      },
      error: () => {
        this.saving.set(false);
        this.toast.error('Could not add availability slot.');
      },
    });
  }

  protected check(): void {
    if (this.checkForm.invalid || this.checking()) {
      this.checkForm.markAllAsTouched();
      return;
    }

    const value = this.checkForm.getRawValue();
    if (value.end <= value.start) {
      this.toast.error('End date must be after start date.');
      return;
    }

    this.checking.set(true);
    this.availability.set(null);
    this.api.checkAvailability(value.guideId, value.start, value.end)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (result) => {
          this.availability.set(result.available);
          this.checking.set(false);
        },
        error: () => {
          this.checking.set(false);
          this.toast.error('Could not check availability.');
        },
      });
  }
}
