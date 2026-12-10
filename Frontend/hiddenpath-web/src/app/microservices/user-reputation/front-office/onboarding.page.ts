import { Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { AuthService } from '@core/auth/auth.service';
import { ToastService } from '@shared/ui/toast.service';
import { UsersApi } from '../data-access/users.api';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { guideApplicationForm } from '../data-access/guide-application.form';
import { GuideApplicationForm } from '../ui/guide-application-form';

/**
 * First login (right after registration): create the HiddenPath profile (POST /api/users).
 * Choosing "local guide" also sends a guide application (an admin approves it).
 */
@Component({
  selector: 'app-onboarding',
  imports: [MatCardModule, MatButtonModule, MatButtonToggleModule, MatFormFieldModule, MatInputModule, ReactiveFormsModule,
    GuideApplicationForm],
  template: `
    <mat-card class="card">
      <h1>Welcome to HiddenPath, {{ auth.displayName() }}</h1>
      <p class="muted">Complete your profile to continue. Your name and email come from your HiddenPath account.</p>

      @if (!auth.hasRole('guide')) {
        <h2>What brings you here?</h2>
        <mat-button-toggle-group hideSingleSelectionIndicator [value]="kind()" (change)="kind.set($event.value)" aria-label="Account type" class="kind">
          <mat-button-toggle value="traveler">I want to travel</mat-button-toggle>
          <mat-button-toggle value="guide">I'm a local guide</mat-button-toggle>
        </mat-button-toggle-group>
      }

      <form [formGroup]="form" (ngSubmit)="save()">
        <div class="grid">
          <mat-form-field appearance="outline"><mat-label>Phone</mat-label><input matInput formControlName="phone" autocomplete="tel"></mat-form-field>
          <mat-form-field appearance="outline"><mat-label>Country</mat-label><input matInput formControlName="country" autocomplete="country-name"></mat-form-field>
          <mat-form-field appearance="outline" class="wide"><mat-label>Avatar URL</mat-label><input matInput formControlName="avatarUrl" type="url"></mat-form-field>
          <mat-form-field appearance="outline" class="wide"><mat-label>Bio</mat-label><textarea matInput rows="3" formControlName="bio" maxlength="1000"></textarea></mat-form-field>
        </div>
        @if (kind() === 'guide') {
          <h2>Your guide application</h2>
          <p class="muted">You can travel right away. An admin reviews your application, then your guide space opens.</p>
          <app-guide-application-form [form]="guide" />
        }
        <div class="actions">
          <button mat-flat-button type="submit" [disabled]="form.invalid || (kind() === 'guide' && guide.invalid) || saving()">
            {{ kind() === 'guide' ? 'Create profile and apply' : 'Create my profile' }}
          </button>
        </div>
      </form>
    </mat-card>
  `,
  styles: `
    :host { display: flex; justify-content: center; }
    .card { max-width: 680px; width: 100%; padding: 24px; }
    h1 { margin-top: 0; } h2 { font-size: 16px; margin: 16px 0 8px; }
    .kind { margin-bottom: 16px; }
    .grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 16px; }
    .wide { grid-column: 1 / -1; }
    .actions { display: flex; justify-content: flex-end; margin-top: 8px; }
    @media (max-width: 600px) { .grid { grid-template-columns: 1fr; } }
  `,
})
export class OnboardingPage {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(UsersApi);
  private readonly applications = inject(GuideApplicationsApi);
  private readonly store = inject(CurrentUserStore);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);
  protected readonly kind = signal<'traveler' | 'guide'>('traveler');
  protected readonly saving = signal(false);
  protected readonly form = this.fb.nonNullable.group({
    phone: [''], country: [''], avatarUrl: [''], bio: ['', Validators.maxLength(1000)],
  });
  protected readonly guide = guideApplicationForm(this.fb);

  async save(): Promise<void> {
    this.saving.set(true);
    const v = this.form.getRawValue();
    try {
      const user = await firstValueFrom(this.api.createMe({
        phone: v.phone || null, country: v.country || null, avatarUrl: v.avatarUrl || null, bio: v.bio || null,
      }));
      this.store.set(user);
      if (this.kind() === 'guide') {
        try {
          await firstValueFrom(this.applications.apply(this.guide.getRawValue()));
          this.toast.success('Profile created and guide application sent');
        } catch {
          // profile exists; the user can apply again from "Become a guide"
        }
        await this.router.navigateByUrl('/app/account/become-guide');
      } else {
        await this.router.navigateByUrl('/app/account');
      }
    } catch {
      this.saving.set(false);
    }
  }
}
