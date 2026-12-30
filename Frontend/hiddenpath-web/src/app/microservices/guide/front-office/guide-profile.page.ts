import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { GuideApi } from '../data-access/guide.api';
import { Guide } from '../data-access/models';
import { ToastService } from '@shared/ui/toast.service';

@Component({
  selector: 'app-guide-profile',
  standalone: true,
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule],
  template: `
    <main class="guide-page">
      <a class="back-link" href="/app/guides">← Back to dashboard</a>

      <section class="guide-heading">
        <span>GUIDE SPACE</span>
        <h1>My guide profile</h1>
        <p>Create or update your professional guide information.</p>
      </section>

      @if (loading()) {
        <p role="status">Loading profile...</p>
      } @else {
        <section class="profile-card">
          @if (profile()) {
            <div class="profile-summary">
              <mat-icon>account_circle</mat-icon>
              <div>
                <h2>Profile found</h2>
                <p>Guide ID: {{ profile()!.id }} · User ID: {{ profile()!.userId }}</p>
              </div>
            </div>
          }

          <form [formGroup]="form" (ngSubmit)="save()">
            <mat-form-field appearance="outline">
              <mat-label>User ID</mat-label>
              <input matInput type="number" formControlName="userId" min="1" required />
              <mat-hint>Numeric user ID required by the current backend.</mat-hint>
              @if (form.controls.userId.hasError('required')) {
                <mat-error>User ID is required.</mat-error>
              }
              @if (form.controls.userId.hasError('min')) {
                <mat-error>User ID must be positive.</mat-error>
              }
            </mat-form-field>

            <mat-form-field appearance="outline">
              <mat-label>Professional profile</mat-label>
              <textarea matInput rows="6" formControlName="profil"
                placeholder="Describe your experience, specialties and languages..." required></textarea>
              @if (form.controls.profil.hasError('required')) {
                <mat-error>Profile description is required.</mat-error>
              }
            </mat-form-field>

            <div class="actions">
              <button mat-flat-button type="submit" [disabled]="saving()">
                <mat-icon>save</mat-icon>
                {{ saving() ? 'Saving...' : profile() ? 'Update profile' : 'Create profile' }}
              </button>
              @if (profile()) {
                <button mat-button type="button" (click)="remove()" [disabled]="saving()">
                  <mat-icon>delete</mat-icon> Delete profile
                </button>
              }
            </div>
          </form>
        </section>
      }
    </main>
  `,
  styles: `
    .guide-page { max-width: 850px; margin: auto; padding: 28px; color: #172b4d; }
    .back-link { color: #167d78; text-decoration: none; }
    .guide-heading { margin: 28px 0; }
    .guide-heading > span { color: #168f85; font-size: 12px; font-weight: 700; letter-spacing: 2px; }
    h1 { font-size: 34px; margin: 10px 0; }
    .guide-heading p { color: #64748b; }
    .profile-card { padding: 28px; border: 1px solid #e2e8f0; border-radius: 18px; background: white; }
    .profile-summary { display: flex; align-items: center; gap: 14px; margin-bottom: 24px; }
    .profile-summary mat-icon { color: #19a995; font-size: 38px; width: 38px; height: 38px; }
    .profile-summary h2, .profile-summary p { margin: 4px 0; }
    .profile-summary p { color: #64748b; }
    form { display: flex; flex-direction: column; gap: 12px; }
    .actions { display: flex; flex-wrap: wrap; gap: 12px; }
    @media (max-width: 600px) { .guide-page { padding: 16px; } .profile-card { padding: 18px; } }
  `,
})
export class GuideProfilePage implements OnInit {
  private readonly api = inject(GuideApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly toast = inject(ToastService);

  protected readonly profile = signal<Guide | null>(null);
  protected readonly loading = signal(true);
  protected readonly saving = signal(false);

  protected readonly form = this.fb.group({
    userId: [0, [Validators.required, Validators.min(1)]],
    profil: ['', [Validators.required]],
  });

  ngOnInit(): void {
    this.api.getAll().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (guides) => {
        // The backend has no "my profile" endpoint yet.
        // Do not guess which profile belongs to the authenticated Keycloak user.
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.toast.error('Could not load guide profiles.');
      },
    });
  }

  protected save(): void {
    if (this.form.invalid || this.saving()) {
      this.form.markAllAsTouched();
      return;
    }

    const body = this.form.getRawValue();
    this.saving.set(true);

    const request = this.profile()
      ? this.api.update(this.profile()!.id, body)
      : this.api.create(body);

    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (guide) => {
        this.profile.set(guide);
        this.saving.set(false);
        this.toast.success('Guide profile saved.');
      },
      error: () => {
        this.saving.set(false);
        this.toast.error('Could not save guide profile.');
      },
    });
  }

  protected remove(): void {
    const current = this.profile();
    if (!current || this.saving()) return;

    this.saving.set(true);
    this.api.delete(current.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.profile.set(null);
        this.form.reset({ userId: 0, profil: '' });
        this.saving.set(false);
        this.toast.success('Guide profile deleted.');
      },
      error: () => {
        this.saving.set(false);
        this.toast.error('Could not delete guide profile.');
      },
    });
  }
}
