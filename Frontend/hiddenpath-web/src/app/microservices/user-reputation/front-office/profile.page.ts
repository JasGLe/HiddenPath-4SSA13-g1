import { Component, effect, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { ToastService } from '@shared/ui/toast.service';
import { AuthService } from '@core/auth/auth.service';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { userStatusTone } from '../data-access/levels';
import { TrustLevelBadge } from '../ui/level-badges';

/** GET / PATCH /api/users/me */
@Component({
  selector: 'app-profile',
  imports: [DatePipe, ReactiveFormsModule, MatCardModule, MatButtonModule, MatFormFieldModule, MatInputModule,
    PageHeader, StatusChip, TrustLevelBadge],
  template: `
    @if (store.user(); as u) {
      <div class="page">
        <app-page-header title="My profile" subtitle="Visible to other travelers and guides" />
        <div class="row">
          <mat-card class="summary">
            @if (u.avatarUrl) { <img [src]="u.avatarUrl" alt="" class="avatar"> }
            @else { <div class="avatar initials">{{ u.firstName.charAt(0) }}{{ u.lastName.charAt(0) }}</div> }
            <h2>{{ u.firstName }} {{ u.lastName }}</h2>
            <div class="muted">{{ u.email }}</div>
            <div class="chips">
              <app-status-chip [value]="u.status" [tone]="tone(u.status)" />
              @if (auth.hasRole('guide')) { <app-trust-level-badge [level]="u.trustLevel" /> }
            </div>
            <div class="muted">Member since {{ u.createdAt | date: 'MMM y' }}</div>
          </mat-card>
          <mat-card class="grow edit">
            <form [formGroup]="form" (ngSubmit)="save()" class="form">
              <mat-form-field appearance="outline"><mat-label>First name</mat-label><input matInput formControlName="firstName"></mat-form-field>
              <mat-form-field appearance="outline"><mat-label>Last name</mat-label><input matInput formControlName="lastName"></mat-form-field>
              <mat-form-field appearance="outline"><mat-label>Phone</mat-label><input matInput formControlName="phone"></mat-form-field>
              <mat-form-field appearance="outline"><mat-label>Country</mat-label><input matInput formControlName="country"></mat-form-field>
              <mat-form-field appearance="outline" class="wide"><mat-label>Avatar URL</mat-label><input matInput formControlName="avatarUrl" type="url"></mat-form-field>
              <mat-form-field appearance="outline" class="wide"><mat-label>Bio</mat-label><textarea matInput rows="3" formControlName="bio" maxlength="1000"></textarea></mat-form-field>
              <div class="wide actions">
                <button mat-button type="button" (click)="reset()" [disabled]="form.pristine">Cancel</button>
                <button mat-flat-button type="submit" [disabled]="form.invalid || form.pristine || saving()">Save changes</button>
              </div>
            </form>
          </mat-card>
        </div>
      </div>
    }
  `,
  styles: `
    .summary { flex: 1 1 260px; max-width: 340px; padding: 24px; display: flex; flex-direction: column; align-items: center; gap: 8px; text-align: center; }
    .summary h2 { margin: 8px 0 0; }
    .avatar { width: 96px; height: 96px; border-radius: 50%; object-fit: cover; }
    .initials { display: flex; align-items: center; justify-content: center; font-size: 32px; font-weight: 500;
      background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container); }
    .chips { display: flex; gap: 8px; flex-wrap: wrap; justify-content: center; }
    .edit { padding: 24px; }
    .form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 16px; }
    .wide { grid-column: 1 / -1; } .actions { display: flex; justify-content: flex-end; gap: 8px; }
    @media (max-width: 700px) { .form { grid-template-columns: 1fr; } .summary { max-width: none; } }
  `,
})
export class ProfilePage {
  protected readonly store = inject(CurrentUserStore);
  protected readonly auth = inject(AuthService);
  private readonly api = inject(UsersApi);
  private readonly toast = inject(ToastService);
  protected readonly saving = signal(false);
  protected readonly tone = userStatusTone;
  protected readonly form = inject(FormBuilder).nonNullable.group({
    firstName: ['', Validators.required], lastName: ['', Validators.required],
    phone: [''], country: [''], avatarUrl: [''], bio: ['', Validators.maxLength(1000)],
  });

  constructor() {
    effect(() => { if (this.store.user()) this.reset(); });
  }

  reset(): void {
    const u = this.store.user();
    if (!u) return;
    this.form.reset({ firstName: u.firstName, lastName: u.lastName, phone: u.phone ?? '', country: u.country ?? '',
      avatarUrl: u.avatarUrl ?? '', bio: u.bio ?? '' });
  }

  save(): void {
    this.saving.set(true);
    this.api.updateMe(this.form.getRawValue()).subscribe({
      next: (u) => { this.store.set(u); this.saving.set(false); this.toast.success('Profile saved'); },
      error: () => this.saving.set(false),
    });
  }
}
