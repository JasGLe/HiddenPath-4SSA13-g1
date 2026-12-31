import { Component, computed, DestroyRef, inject, input, OnInit, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { AbstractControl, FormControl, FormGroup, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { BookingReadiness, Experience, GuideProfileOption } from '../data-access/models';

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
 * calendar is the one connected by the guide. The owner connects that calendar once, from a list.
 */
@Component({
  selector: 'app-experience-availability',
  imports: [DatePipe, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule],
  template: `
    <section class="ex-panel ex-pad" aria-label="Availability">
      <h2 class="ex-section-title">Availability</h2>

      @if (canManage()) {
        <div class="ex-form av-owner">
          <p class="ex-muted">Connect your guide calendar once: travelers will then only choose a date.</p>
          @if (profilesError()) {
            <p class="ex-muted" role="status">The list of guide profiles is unavailable for now.
              <button mat-button type="button" (click)="loadProfiles()">Retry</button></p>
          } @else if (profiles(); as list) {
            @if (list.length === 0) {
              <p class="ex-muted" role="status">No guide profile is registered yet.</p>
            } @else {
              <mat-form-field>
                <mat-label>Your guide profile</mat-label>
                <mat-select [formControl]="profile">
                  <mat-option [value]="null">No calendar</mat-option>
                  @for (p of list; track p.id) { <mat-option [value]="p.id">{{ p.label }} (no. {{ p.id }})</mat-option> }
                </mat-select>
              </mat-form-field>
              <button mat-stroked-button type="button" (click)="link()" [disabled]="linking()">
                {{ linking() ? 'Saving...' : 'Save calendar' }}
              </button>
            }
          } @else {
            <p class="ex-muted">Loading the guide profiles...</p>
          }
        </div>
      }

      @if (experience().status === 'PUBLISHED') {
        @if (connected()) {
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
          </form>
        } @else if (!canManage()) {
          <p class="ex-muted" role="status">The guide has not shared a calendar for this experience yet.</p>
        }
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
  readonly linked = output<Experience>();

  private readonly api = inject(ExperiencesApi);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly now = localIso(new Date()).slice(0, 16);
  protected readonly profiles = signal<GuideProfileOption[] | null>(null);
  protected readonly profilesError = signal(false);
  protected readonly linking = signal(false);
  protected readonly checking = signal(false);
  protected readonly checkError = signal(false);
  protected readonly result = signal<BookingReadiness | null>(null);
  protected readonly end = signal<Date | null>(null);
  protected readonly connected = computed(() => this.experience().guideProfileId != null);

  readonly profile = new FormControl<number | null>(null);
  readonly start = new FormControl('', { nonNullable: true, validators: [Validators.required, inTheFuture] });
  protected readonly form = new FormGroup({ start: this.start });

  ngOnInit(): void {
    // an answer is only valid for the date it was asked for
    this.start.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((v) => {
      this.clear();
      this.end.set(v ? new Date(new Date(v).getTime() + this.experience().durationMinutes * 60_000) : null);
    });
    if (this.canManage()) {
      this.profile.setValue(this.experience().guideProfileId ?? null);
      this.loadProfiles();
    }
  }

  protected loadProfiles(): void {
    this.profilesError.set(false);
    this.api.guideProfiles().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (list) => this.profiles.set(list),
      error: () => this.profilesError.set(true),
    });
  }

  link(): void {
    this.linking.set(true);
    this.api.linkGuideProfile(this.experience().id, this.profile.value).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (e) => {
        this.linking.set(false);
        this.clear();
        this.toast.success(e.guideProfileId == null ? 'Calendar disconnected' : 'Calendar connected');
        this.linked.emit(e);
      },
      error: () => this.linking.set(false),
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
        error: () => { this.checking.set(false); if (this.start.value === asked) { this.checkError.set(true); } },
      });
  }

  protected message(r: BookingReadiness): string {
    if (r.bookable) { return 'The guide is available at this time.'; }
    return r.guideAvailable ? 'This experience cannot be booked for now.' : 'The guide is not available at this time.';
  }

  private clear(): void {
    this.result.set(null);
    this.checkError.set(false);
  }
}
