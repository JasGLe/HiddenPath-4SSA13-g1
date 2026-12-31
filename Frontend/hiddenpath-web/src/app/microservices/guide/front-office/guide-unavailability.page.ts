import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { GuideApi } from '../data-access/guide.api';
import { Guide, UnavailabilityPeriod } from '../data-access/models';
import { ToastService } from '@shared/ui/toast.service';
import { Unavailable } from '@shared/ui/unavailable';

@Component({
  selector: 'app-guide-unavailability',
  standalone: true,
  imports: [RouterLink, DatePipe, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, Unavailable],
  template: `
    <main class="guide-page">
      <a routerLink="/app/guides" class="back-link">← Back to dashboard</a>

      <header>
        <span>GUIDE SPACE</span>
        <h1>Unavailability periods</h1>
        <p>Declare the periods when you are not available for bookings.</p>
      </header>

      <section class="panel">
        <h2><mat-icon>event_busy</mat-icon> Declare unavailability</h2>
        @if (loadingGuide()) {
          <p role="status">Loading your calendar...</p>
        } @else if (guideError()) {
          <app-unavailable title="Calendar unavailable" service="guide" [error]="guideError()" (retry)="loadGuide()" />
        } @else {
        <form [formGroup]="form" (ngSubmit)="submit()">
          <mat-form-field appearance="outline">
            <mat-label>Start date and time</mat-label>
            <input matInput type="datetime-local" formControlName="startDateTime" required />
          </mat-form-field>

          <mat-form-field appearance="outline">
            <mat-label>End date and time</mat-label>
            <input matInput type="datetime-local" formControlName="endDateTime" required />
          </mat-form-field>

          @if (formError()) {
            <p class="error">{{ formError() }}</p>
          }

          <button mat-flat-button type="submit" [disabled]="saving()">
            <mat-icon>add</mat-icon>
            {{ saving() ? 'Saving...' : 'Declare period' }}
          </button>
        </form>
        }
      </section>

      @if (guide()) {
      <section class="panel">
        <div class="list-heading">
          <h2><mat-icon>list_alt</mat-icon> Registered periods</h2>
          <button mat-stroked-button type="button" (click)="loadPeriods()" [disabled]="loading()">
            <mat-icon>refresh</mat-icon> Refresh
          </button>
        </div>

        @if (loading()) {
          <p role="status">Loading periods...</p>
        } @else if (periods().length === 0) {
          <div class="empty">
            <mat-icon>event_available</mat-icon>
            <p>You have not declared any unavailability.</p>
          </div>
        } @else {
          <div class="period-list">
            @for (period of periods(); track period.id) {
              <article class="period-card">
                <mat-icon>event_busy</mat-icon>
                <div>
                  <strong>{{ period.startDateTime | date:'medium' }}</strong>
                  <span>Until {{ period.endDateTime | date:'medium' }}</span>
                </div>
              </article>
            }
          </div>
        }
      </section>
      }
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
    h2 mat-icon, .period-card > mat-icon { color: #19a995; }
    form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
    form button, .error { grid-column: 1 / -1; justify-self: start; }
    .error { color: #b42318; }
    .list-heading { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
    .period-list { display: grid; gap: 12px; }
    .period-card { display: flex; align-items: center; gap: 14px; padding: 16px; border: 1px solid #e2e8f0; border-radius: 12px; }
    .period-card div { display: flex; flex-direction: column; gap: 5px; }
    .period-card span { color: #64748b; font-size: 13px; }
    .empty { display: flex; align-items: center; gap: 10px; color: #64748b; }
    @media (max-width: 650px) { .guide-page { padding: 16px; } form { grid-template-columns: 1fr; } .panel { padding: 18px; } .list-heading { align-items: flex-start; flex-direction: column; } }
  `,
})
export class GuideUnavailabilityPage implements OnInit {
  private readonly api = inject(GuideApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly toast = inject(ToastService);

  protected readonly periods = signal<UnavailabilityPeriod[]>([]);
  protected readonly guide = signal<Guide | null>(null);
  protected readonly loadingGuide = signal(true);
  protected readonly guideError = signal<unknown>(null);
  protected readonly loading = signal(false);
  protected readonly saving = signal(false);
  protected readonly formError = signal('');

  protected readonly form = this.fb.group({
    startDateTime: ['', Validators.required],
    endDateTime: ['', Validators.required],
  });

  ngOnInit(): void {
    this.loadGuide();
  }

  protected loadGuide(): void {
    this.loadingGuide.set(true);
    this.guideError.set(null);
    this.api.me().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (guide) => {
        this.guide.set(guide);
        this.loadingGuide.set(false);
        this.loadPeriods();
      },
      error: (err) => {
        this.guideError.set(err);
        this.loadingGuide.set(false);
      },
    });
  }

  protected loadPeriods(): void {
    const guide = this.guide();
    if (!guide) return;

    this.loading.set(true);
    this.api.getUnavailability(guide.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (periods) => {
        this.periods.set(periods);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.toast.error('Could not load unavailability periods.');
      },
    });
  }

  protected submit(): void {
    const guide = this.guide();
    if (!guide || this.form.invalid || this.saving()) {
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
    this.api.declareUnavailability(guide.id, {
      startDateTime: value.startDateTime,
      endDateTime: value.endDateTime,
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.saving.set(false);
        this.toast.success('Unavailability period declared.');
        this.loadPeriods();
      },
      error: () => {
        this.saving.set(false);
        this.toast.error('Could not declare unavailability.');
      },
    });
  }
}
