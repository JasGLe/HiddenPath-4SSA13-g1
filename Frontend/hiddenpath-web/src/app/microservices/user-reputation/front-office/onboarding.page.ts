import { Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { AuthService } from '@core/auth/auth.service';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';

/** First login: create the HiddenPath profile (POST /api/users). Name and email come from Keycloak. */
@Component({
  selector: 'app-onboarding',
  imports: [MatCardModule, MatButtonModule, MatFormFieldModule, MatInputModule, ReactiveFormsModule],
  template: `
    <mat-card class="card">
      <h1>Welcome to HiddenPath, {{ auth.displayName() }}</h1>
      <p class="muted">Complete your profile to continue. Your name and email come from your HiddenPath account.</p>
      <form [formGroup]="form" (ngSubmit)="save()" class="form">
        <mat-form-field appearance="outline"><mat-label>Phone</mat-label><input matInput formControlName="phone" autocomplete="tel"></mat-form-field>
        <mat-form-field appearance="outline"><mat-label>Country</mat-label><input matInput formControlName="country" autocomplete="country-name"></mat-form-field>
        <mat-form-field appearance="outline" class="wide"><mat-label>Avatar URL</mat-label><input matInput formControlName="avatarUrl" type="url"></mat-form-field>
        <mat-form-field appearance="outline" class="wide"><mat-label>Bio</mat-label><textarea matInput rows="3" formControlName="bio" maxlength="1000"></textarea></mat-form-field>
        <div class="wide actions"><button mat-flat-button type="submit" [disabled]="form.invalid || saving()">Create my profile</button></div>
      </form>
    </mat-card>
  `,
  styles: `
    :host { display: flex; justify-content: center; }
    .card { max-width: 640px; width: 100%; padding: 24px; }
    h1 { margin-top: 0; }
    .form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 16px; }
    .wide { grid-column: 1 / -1; }
    .actions { display: flex; justify-content: flex-end; }
    @media (max-width: 600px) { .form { grid-template-columns: 1fr; } }
  `,
})
export class OnboardingPage {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(UsersApi);
  private readonly store = inject(CurrentUserStore);
  private readonly router = inject(Router);
  protected readonly saving = signal(false);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    phone: [''], country: [''], avatarUrl: [''], bio: ['', Validators.maxLength(1000)],
  });

  save(): void {
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.api.createMe({ phone: v.phone || null, country: v.country || null, avatarUrl: v.avatarUrl || null, bio: v.bio || null })
      .subscribe({
        next: (u) => { this.store.set(u); this.router.navigateByUrl('/app/account/profile'); },
        error: () => this.saving.set(false),
      });
  }
}
