import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { StatusChip } from '@shared/ui/status-chip';
import { Unavailable } from '@shared/ui/unavailable';
import { ToastService } from '@shared/ui/toast.service';
import { AuthService } from '@core/auth/auth.service';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { Reputation } from '../data-access/models';
import { label, nextTrustLevel, trustLevelRequirements, userStatusTone } from '../data-access/levels';
import { TrustLevelBadge } from '../ui/level-badges';
import { RequirementList } from '../ui/requirement-list';
import { Avatar } from '../ui/avatar';

/** GET / PATCH /api/users/me */
@Component({
  selector: 'app-profile',
  imports: [DatePipe, ReactiveFormsModule, MatIconModule, MatButtonModule, MatFormFieldModule, MatInputModule,
    StatusChip, TrustLevelBadge, RequirementList, Avatar, Unavailable],
  template: `
    @if (store.user(); as u) {
      <div class="ur-page">
        <section class="ur-card hero">
          <div class="cover"><span class="ur-kicker">My profile</span></div>
          <div class="body">
            <app-avatar [name]="u.firstName + ' ' + u.lastName" [src]="u.avatarUrl" [size]="104" [ring]="true" />
            <div class="id">
              <h1>{{ u.firstName }} {{ u.lastName }}</h1>
              <div class="meta">
                <span><mat-icon>mail</mat-icon>{{ u.email }}</span>
                @if (u.country) { <span><mat-icon>place</mat-icon>{{ u.country }}</span> }
                <span><mat-icon>event</mat-icon>Member since {{ u.createdAt | date: 'MMMM y' }}</span>
              </div>
            </div>
            <div class="chips">
              <app-status-chip [value]="u.status" [label]="pretty(u.status)" [tone]="tone(u.status)" />
              @if (auth.hasRole('guide')) { <app-trust-level-badge [level]="u.trustLevel" /> }
            </div>
          </div>
        </section>

        <div class="ur-grid-12">
          <section class="ur-card ur-pad" [class]="auth.hasRole('guide') ? 'ur-span-8' : 'span-all'">
            <div class="ur-card-head"><div><h2 class="ur-title">Personal information</h2>
              <span class="ur-muted">Visible to other travelers and guides</span></div></div>
            <form [formGroup]="form" (ngSubmit)="save()" class="form">
              <mat-form-field appearance="outline"><mat-label>First name</mat-label><input matInput formControlName="firstName"></mat-form-field>
              <mat-form-field appearance="outline"><mat-label>Last name</mat-label><input matInput formControlName="lastName"></mat-form-field>
              <mat-form-field appearance="outline"><mat-label>Phone</mat-label><mat-icon matPrefix>call</mat-icon><input matInput formControlName="phone"></mat-form-field>
              <mat-form-field appearance="outline"><mat-label>Country</mat-label><mat-icon matPrefix>public</mat-icon><input matInput formControlName="country"></mat-form-field>
              <mat-form-field appearance="outline" class="wide"><mat-label>Avatar URL</mat-label><mat-icon matPrefix>image</mat-icon><input matInput formControlName="avatarUrl" type="url"></mat-form-field>
              <mat-form-field appearance="outline" class="wide"><mat-label>Bio</mat-label><textarea matInput rows="4" formControlName="bio" maxlength="1000"></textarea>
                <mat-hint align="end">{{ form.controls.bio.value.length }} / 1000</mat-hint></mat-form-field>
              <div class="wide actions">
                @if (form.dirty) { <span class="ur-muted unsaved"><mat-icon>edit_note</mat-icon> Unsaved changes</span> }
                <button mat-button type="button" (click)="reset()" [disabled]="form.pristine">Cancel</button>
                <button mat-flat-button type="submit" [disabled]="form.invalid || form.pristine || saving()"><mat-icon>check</mat-icon> Save changes</button>
              </div>
            </form>
          </section>

          @if (auth.hasRole('guide')) {
            <section class="ur-card ur-pad ur-span-4 progress">
              <span class="ur-kicker">Guide trust level</span>
              <div class="lvl"><mat-icon>workspace_premium</mat-icon>{{ levelLabel() }}</div>
              @if (repError()) {
                <app-unavailable title="Progress unavailable" service="reputation" [error]="repError()" (retry)="loadReputation()" />
              } @else if (nextLevel()) {
                <div class="ur-muted">Progress to <b>{{ nextLevel() }}</b></div>
                <app-requirement-list [items]="requirements()" />
              } @else if (rep()) {
                <div class="ur-muted">Highest trust level reached. Well done!</div>
              }
            </section>
          }
        </div>
      </div>
    }
  `,
  styles: `
    .hero { overflow: hidden; }
    .cover { height: 120px; background: var(--ur-hero); padding: 18px 24px; box-sizing: border-box; border-bottom: 1px solid #ece9fb; }
    .body { display: flex; align-items: flex-start; flex-wrap: wrap; gap: 20px; padding: 0 24px 22px; margin-top: -52px; }
    .id { flex: 1 1 260px; margin-top: 66px; }
    h1 { margin: 0 0 8px; font-size: 26px; font-weight: 700; letter-spacing: -0.02em; color: #101828; }
    .meta { display: flex; flex-wrap: wrap; gap: 6px 18px; color: #475467; font-size: 14px; }
    .meta span { display: inline-flex; align-items: center; gap: 6px; }
    .meta mat-icon { font-size: 18px; width: 18px; height: 18px; color: #98a2b3; }
    .chips { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; margin-top: 70px; }
    .span-all { grid-column: 1 / -1; }
    .form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 4px 16px; }
    .form mat-icon[matPrefix] { color: #98a2b3; }
    .wide { grid-column: 1 / -1; }
    .actions { display: flex; justify-content: flex-end; align-items: center; gap: 8px; margin-top: 8px; }
    .unsaved { display: inline-flex; align-items: center; gap: 4px; margin-right: auto; }
    .progress { display: flex; flex-direction: column; gap: 8px; align-self: start; }
    .lvl { display: flex; align-items: center; gap: 8px; font-size: 24px; font-weight: 700; color: #101828; }
    .lvl mat-icon { color: #e0a100; font-size: 28px; width: 28px; height: 28px; }
    @media (max-width: 700px) { .form { grid-template-columns: 1fr; } }
  `,
})
export class ProfilePage {
  protected readonly store = inject(CurrentUserStore);
  protected readonly auth = inject(AuthService);
  private readonly api = inject(UsersApi);
  private readonly toast = inject(ToastService);
  protected readonly saving = signal(false);
  protected readonly tone = userStatusTone;
  protected readonly pretty = label;
  protected readonly levelLabel = computed(() => label(this.store.user()?.trustLevel ?? 'NEWCOMER'));
  protected readonly rep = signal<Reputation | null>(null);
  protected readonly repError = signal<unknown>(null);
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
    effect(() => { if (this.store.id() && this.auth.hasRole('guide')) untracked(() => this.loadReputation()); });
  }

  /** Only guides have a trust level to follow. */
  loadReputation(): void {
    this.repError.set(null);
    this.api.reputation(this.store.id()!).subscribe({ next: (r) => this.rep.set(r), error: (e) => this.repError.set(e) });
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
