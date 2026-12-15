import { Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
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
  imports: [MatIconModule, MatButtonModule, MatFormFieldModule, MatInputModule, ReactiveFormsModule,
    GuideApplicationForm],
  template: `
    <div class="ur-card wrap">
      <div class="top">
        <span class="logo"><mat-icon>explore</mat-icon></span>
        <span class="ur-kicker">Step 1 of 1 · Your profile</span>
        <h1>Welcome to HiddenPath, {{ auth.displayName() }} 👋</h1>
        <p>Complete your profile to continue. Your name and email come from your HiddenPath account.</p>
      </div>
      <div class="content">
        @if (!auth.hasRole('guide')) {
          <h2>What brings you here?</h2>
          <div class="choices" role="radiogroup" aria-label="Account type">
            <button type="button" role="radio" class="choice" [class.on]="kind() === 'traveler'" [attr.aria-checked]="kind() === 'traveler'" (click)="kind.set('traveler')">
              <span class="ur-icon-tile ur-tone-blue"><mat-icon>luggage</mat-icon></span>
              <b>I want to travel</b><span class="ur-muted">Book hidden experiences with locals</span>
              <mat-icon class="check">check_circle</mat-icon>
            </button>
            <button type="button" role="radio" class="choice" [class.on]="kind() === 'guide'" [attr.aria-checked]="kind() === 'guide'" (click)="kind.set('guide')">
              <span class="ur-icon-tile ur-tone-violet"><mat-icon>hiking</mat-icon></span>
              <b>I'm a local guide</b><span class="ur-muted">Share the places only you know</span>
              <mat-icon class="check">check_circle</mat-icon>
            </button>
          </div>
        }
        <form [formGroup]="form" (ngSubmit)="save()">
          <h2>About you</h2>
          <div class="grid">
            <mat-form-field appearance="outline"><mat-label>Phone</mat-label><mat-icon matPrefix>call</mat-icon><input matInput formControlName="phone" autocomplete="tel"></mat-form-field>
            <mat-form-field appearance="outline"><mat-label>Country</mat-label><mat-icon matPrefix>public</mat-icon><input matInput formControlName="country" autocomplete="country-name"></mat-form-field>
            <mat-form-field appearance="outline" class="wide"><mat-label>Avatar URL</mat-label><mat-icon matPrefix>image</mat-icon><input matInput formControlName="avatarUrl" type="url"></mat-form-field>
            <mat-form-field appearance="outline" class="wide"><mat-label>Bio</mat-label><textarea matInput rows="3" formControlName="bio" maxlength="1000"></textarea></mat-form-field>
          </div>
          @if (kind() === 'guide') {
            <div class="guide">
              <h2>Your guide application</h2>
              <p class="ur-muted">You can travel right away. An admin reviews your application, then your guide space opens.</p>
              <app-guide-application-form [form]="guide" />
            </div>
          }
          <div class="actions">
            <button mat-flat-button type="submit" [disabled]="form.invalid || (kind() === 'guide' && guide.invalid) || saving()">
              {{ kind() === 'guide' ? 'Create profile and apply' : 'Create my profile' }} <mat-icon iconPositionEnd>arrow_forward</mat-icon>
            </button>
          </div>
        </form>
      </div>
    </div>
  `,
  styles: `
    :host { display: flex; justify-content: center; padding: 8px 0 32px; }
    .wrap { max-width: 720px; width: 100%; overflow: hidden; animation: urRise .45s ease; }
    .top { padding: 32px 32px 24px; background: var(--ur-hero); border-bottom: 1px solid #ece9fb; }
    .logo { width: 44px; height: 44px; border-radius: 14px; display: grid; place-items: center; color: #fff; margin-bottom: 14px;
      background: linear-gradient(135deg, #2f6bff, #7a4cf0); box-shadow: 0 8px 20px -8px rgba(47, 107, 255, .7); }
    h1 { margin: 6px 0 6px; font-size: 26px; font-weight: 700; letter-spacing: -0.02em; color: #101828; }
    .top p { margin: 0; color: #475467; }
    .content { padding: 24px 32px 28px; }
    h2 { font-size: 15px; font-weight: 600; margin: 8px 0 12px; color: #101828; }
    .choices { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-bottom: 16px; }
    .choice { position: relative; display: flex; flex-direction: column; align-items: flex-start; gap: 6px; padding: 16px; text-align: left;
      border: 1.5px solid #e4e7ec; border-radius: 16px; background: #fff; cursor: pointer; font: inherit; color: #101828;
      transition: border-color .15s ease, box-shadow .15s ease, transform .15s ease; }
    .choice:hover { transform: translateY(-2px); }
    .choice.on { border-color: #2f6bff; box-shadow: 0 0 0 4px #e8efff; }
    .check { position: absolute; top: 14px; right: 14px; color: #2f6bff; opacity: 0; transition: opacity .15s ease; }
    .choice.on .check { opacity: 1; }
    .grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 4px 16px; }
    .grid mat-icon[matPrefix] { color: #98a2b3; }
    .wide { grid-column: 1 / -1; }
    .guide { margin-top: 8px; padding: 16px 18px 4px; border-radius: 16px; background: #faf8ff; border: 1px solid #ece6ff; animation: urRise .3s ease; }
    .guide h2 { margin-top: 0; } .guide p { margin: -6px 0 12px; }
    .actions { display: flex; justify-content: flex-end; margin-top: 16px; }
    @media (max-width: 600px) { .grid, .choices { grid-template-columns: 1fr; } .top, .content { padding-left: 20px; padding-right: 20px; } }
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
