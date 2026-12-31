import { Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { AbstractControl, FormControl, FormGroup, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { ExperiencesApi } from '../data-access/experiences.api';
import { BookingReadiness, Experience } from '../data-access/models';
import { ExperienceSession } from '../data-access/session';

/** Local date and time without time zone, as expected by the API (2027-01-31T09:30:00). */
export function localIso(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:00`;
}

function inTheFuture(c: AbstractControl<string>): ValidationErrors | null {
  return c.value && new Date(c.value).getTime() <= Date.now() ? { past: true } : null;
}

/**
 * Availability of the guide. The traveler only picks a start: the end comes from the duration and the
 * calendar is the one of the guide of the experience, so there is nothing to connect.
 */
@Component({
  selector: 'app-experience-availability',
  imports: [DatePipe, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, RouterLink],
  template: `
    <section class="ex-panel ex-pad" aria-label="Availability">
      <h2 class="ex-section-title">Availability</h2>

      @if (canManage()) {
        <p class="ex-muted av-owner">Travelers see the times opened in the guide's own calendar.
          @if (session.isGuide()) { <a routerLink="/app/guides/availability">Open my availability</a> }</p>
      }

      @if (experience().status === 'PUBLISHED') {
          <form class="ex-form" [formGroup]="form" (ngSubmit)="check()" aria-label="Check availability">
            <mat-form-field>
              <mat-label>When would you like to start?</mat-label>
              <input matInput type="datetime-local" [formControl]="start" [min]="now" required />
              @if (start.hasError('past')) { <mat-error>Choose a date in the future.</mat-error> }
            </mat-form-field>
            @if (end(); as e) { <p class="ex-muted">Ends at {{ e | date: 'HH:mm, MMM d' }} ({{ experience().durationMinutes }} min)</p> }
            <button mat-stroked-button type="submit" [disabled]="start.invalid || checking()">
              {{ checking() ? 'Checking...' : 'Check availability' }}
            </button>
            @if (result(); as r) {
              <p role="status" class="av-result" [class.av-ok]="r.bookable" [class.av-ko]="!r.bookable">
                <mat-icon aria-hidden="true">{{ r.bookable ? 'check_circle' : 'event_busy' }}</mat-icon> {{ message(r) }}
              </p>
            }
            @if (checkError()) {
              <p role="alert" class="av-result av-ko"><mat-icon aria-hidden="true">cloud_off</mat-icon>
                The guide's calendar cannot be checked right now. Please try again later.</p>
            }
            @if (noCalendar()) {
              <p role="status" class="av-result av-ko"><mat-icon aria-hidden="true">event_busy</mat-icon>
                The guide has not opened a calendar yet.</p>
            }
          </form>
      }
    </section>
  `,
  styles: `
    .av-owner { margin-bottom: 16px; }
    .av-result { display: flex; gap: 6px; align-items: center; margin: 0; }
    .av-result .mat-icon { flex-shrink: 0; }
    .av-ok { color: var(--ex-green-ink); }
    .av-ko { color: var(--ex-rose-ink); }
  `,
})
export class ExperienceAvailability implements OnInit {
  readonly experience = input.required<Experience>();
  readonly canManage = input(false);

  private readonly api = inject(ExperiencesApi);
  protected readonly session = inject(ExperienceSession);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly now = localIso(new Date()).slice(0, 16);
  protected readonly checking = signal(false);
  protected readonly checkError = signal(false);
  protected readonly noCalendar = signal(false);
  protected readonly result = signal<BookingReadiness | null>(null);
  protected readonly end = signal<Date | null>(null);

  readonly start = new FormControl('', { nonNullable: true, validators: [Validators.required, inTheFuture] });
  protected readonly form = new FormGroup({ start: this.start });

  ngOnInit(): void {
    // an answer is only valid for the date it was asked for
    this.start.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((v) => {
      this.clear();
      this.end.set(v ? new Date(new Date(v).getTime() + this.experience().durationMinutes * 60_000) : null);
    });
  }

  check(): void {
    const end = this.end();
    if (this.start.invalid || !end) { return; }
    const asked = this.start.value;
    this.clear();
    this.checking.set(true);
    this.api.bookingReadiness(this.experience().id, localIso(new Date(asked)), localIso(end))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (r) => { this.checking.set(false); if (this.start.value === asked) { this.result.set(r); } },
        error: (err: HttpErrorResponse) => {
          this.checking.set(false);
          if (this.start.value === asked) { (err.status === 409 ? this.noCalendar : this.checkError).set(true); }
        },
      });
  }

  protected message(r: BookingReadiness): string {
    if (r.bookable) { return 'The guide is available at this time.'; }
    return r.guideAvailable ? 'This experience cannot be booked for now.' : 'The guide is not available at this time.';
  }

  private clear(): void {
    this.result.set(null);
    this.checkError.set(false);
    this.noCalendar.set(false);
  }
}
