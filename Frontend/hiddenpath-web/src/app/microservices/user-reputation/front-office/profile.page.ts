import { Component, computed, effect, inject, signal } from '@angular/core';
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
import { Reputation } from '../data-access/models';
import { label, nextTrustLevel, trustLevelRequirements, userStatusTone } from '../data-access/levels';
import { TrustLevelBadge } from '../ui/level-badges';
import { RequirementList } from '../ui/requirement-list';

/** GET / PATCH /api/users/me */
@Component({
  selector: 'app-profile',
  imports: [DatePipe, ReactiveFormsModule, MatCardModule, MatButtonModule, MatFormFieldModule, MatInputModule,
    PageHeader, StatusChip, TrustLevelBadge, RequirementList],
  template: `
    @if (store.user(); as u) {
      <div class="page">
        <app-page-header title="My profile" subtitle="Visible to other travelers and guides" />
        <div class="row">
          <mat-card class="summary">
            <div class="avatar-ring">
              @if (u.avatarUrl) { <img [src]="u.avatarUrl" alt="" class="avatar"> }
              @else { <div class="avatar initials">{{ u.firstName.charAt(0) }}{{ u.lastName.charAt(0) }}</div> }
            </div>
            <h2>{{ u.firstName }} {{ u.lastName }}</h2>
            <div class="muted">{{ u.email }}</div>
            <div class="chips">
              <app-status-chip [value]="u.status" [tone]="tone(u.status)" />
              @if (auth.hasRole('guide')) { <app-trust-level-badge [level]="u.trustLevel" /> }
            </div>
            <div class="muted">Member since {{ u.createdAt | date: 'MMM y' }}</div>
            @if (auth.hasRole('guide')) {
              <div class="level-progress">
                @if (nextLevel()) {
                  <div class="level-next muted">Progress to {{ nextLevel() }}</div>
                  <app-requirement-list [items]="requirements()" />
                } @else if (rep()) {
                  <div class="muted">Highest trust level reached</div>
                }
              </div>
            }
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
    .summary { flex: 1 1 260px; max-width: 340px; padding: 24px; display: flex; flex-direction: column; align-items: center; gap: 8px; text-align: center; border-radius: 16px; }
    .summary h2 { margin: 8px 0 0; }
    .avatar-ring { padding: 4px; border-radius: 50%; background: linear-gradient(135deg, var(--mat-sys-primary), var(--mat-sys-tertiary)); }
    .avatar { width: 96px; height: 96px; border-radius: 50%; object-fit: cover; display: block; border: 3px solid var(--mat-sys-surface); }
    .initials { width: 96px; height: 96px; border-radius: 50%; display: flex; align-items: center; justify-content: center; font-size: 32px; font-weight: 500;
      background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container); border: 3px solid var(--mat-sys-surface); }
    .chips { display: flex; gap: 8px; flex-wrap: wrap; justify-content: center; }
    .level-progress { width: 100%; margin-top: 8px; padding-top: 12px; border-top: 1px solid var(--mat-sys-outline-variant); text-align: left; }
    .level-next { margin-bottom: 8px; font-weight: 500; }
    .edit { padding: 24px; border-radius: 16px; }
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
  protected readonly rep = signal<Reputation | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    firstName: ['', Validators.required], lastName: ['', Validators.required],
    phone: [''], country: [''], avatarUrl: [''], bio: ['', Validators.maxLength(1000)],
  });

  protected readonly nextLevel = computed(() => {
    const u = this.store.user();
    if (!u) return null;
    const n = nextTrustLevel(u.trustLevel);
    return n ? label(n.level) : null;
  });

  protected readonly requirements = computed(() => {
    const r = this.rep();
    const u = this.store.user();
    if (!r || !u) return [];
    return trustLevelRequirements(u.trustLevel, r.totalReviews, r.averageRating);
  });

  constructor() {
    effect(() => { if (this.store.user()) this.reset(); });
    effect(() => {
      const id = this.store.id();
      if (id) {
        this.api.reputation(id).subscribe({ next: (r) => this.rep.set(r), error: () => {} });
      }
    });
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
