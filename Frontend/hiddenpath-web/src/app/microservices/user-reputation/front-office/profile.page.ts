import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { map } from 'rxjs';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Unavailable } from '@shared/ui/unavailable';
import { ToastService } from '@shared/ui/toast.service';
import { AuthService } from '@core/auth/auth.service';
import { UsersApi } from '../data-access/users.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { Reputation } from '../data-access/models';
import { label, nextTrustLevel, trustLevelRequirements } from '../data-access/levels';
import { TrustLevelBadge } from '../ui/level-badges';
import { RequirementList } from '../ui/requirement-list';
import { Avatar } from '../ui/avatar';
import { Trail, TrailStop } from '../ui/trail';

/** What makes a profile complete, in the order of the trail. */
const PARTS = [
  { key: 'avatarUrl', label: 'Photo', icon: 'add_a_photo' },
  { key: 'country', label: 'Country', icon: 'public' },
  { key: 'bio', label: 'Bio', icon: 'edit' },
  { key: 'phone', label: 'Phone', icon: 'call' },
] as const;

/** GET / PATCH /api/users/me */
@Component({
  selector: 'app-profile',
  imports: [DatePipe, RouterLink, ReactiveFormsModule, MatIconModule, MatButtonModule, MatFormFieldModule, MatInputModule,
    TrustLevelBadge, RequirementList, Avatar, Trail, Unavailable],
  template: `
    @if (store.user(); as u) {
      <div class="home">
        <section class="map top">
          <div class="who">
            <app-avatar [name]="u.firstName + ' ' + u.lastName" [src]="u.avatarUrl" [size]="92" />
            <div>
              <h1>{{ u.firstName }} {{ u.lastName }}</h1>
              <p class="since">Member since {{ u.createdAt | date: 'MMMM y' }}</p>
              <p class="lead">{{ summary() }}</p>
            </div>
          </div>
          <app-trail [stops]="stops()" [pickable]="true" (pick)="focusPart($event)" />
        </section>

        <div class="cols">
          <form class="area" [formGroup]="form" (ngSubmit)="save()">
            <section aria-labelledby="public">
              <h2 id="public">Public profile</h2>
              <p class="hint">Every traveler and guide can see this.</p>
              <div class="fields">
                <mat-form-field appearance="outline"><mat-label>First name</mat-label><input matInput formControlName="firstName" maxlength="255" autocomplete="given-name"><mat-error>Enter your first name</mat-error></mat-form-field>
                <mat-form-field appearance="outline"><mat-label>Last name</mat-label><input matInput formControlName="lastName" maxlength="255" autocomplete="family-name"><mat-error>Enter your last name</mat-error></mat-form-field>
                <mat-form-field appearance="outline"><mat-label>Country</mat-label><input matInput id="part-country" formControlName="country" maxlength="255" autocomplete="country-name"></mat-form-field>
                <mat-form-field appearance="outline" subscriptSizing="dynamic"><mat-label>Photo link</mat-label><input matInput id="part-avatarUrl" formControlName="avatarUrl" type="url" maxlength="255" placeholder="https://">
                  @if (value().avatarUrl && pic.broken()) { <mat-hint class="warn">No picture at this address</mat-hint> }
                  @else { <mat-hint>A picture that is already online</mat-hint> }
                  <mat-error>Start the address with http:// or https://</mat-error></mat-form-field>
                <mat-form-field appearance="outline" class="wide"><mat-label>Bio</mat-label><textarea matInput id="part-bio" rows="5" formControlName="bio" maxlength="1000"></textarea>
                  <mat-hint>What you love to discover, the languages you speak</mat-hint>
                  <mat-hint align="end">{{ value().bio.length }} / 1000</mat-hint></mat-form-field>
              </div>
            </section>
            <section aria-labelledby="private">
              <h2 id="private">Contact</h2>
              <p class="hint">Only you and the HiddenPath team can see this.</p>
              <div class="fields">
                <mat-form-field appearance="outline"><mat-label>Phone</mat-label><input matInput id="part-phone" formControlName="phone" type="tel" maxlength="255" autocomplete="tel"></mat-form-field>
                <div class="email"><span>Email</span><b>{{ u.email }}</b>
                  <a [href]="auth.accountUrl()" target="_blank" rel="noopener">Change email or password</a></div>
              </div>
            </section>
            <div class="actions" [class.dirty]="form.dirty">
              @if (form.dirty) { <span>You have unsaved changes</span> }
              <button mat-button type="button" (click)="reset()" [disabled]="form.pristine || saving()">Cancel</button>
              <button mat-flat-button type="submit" [disabled]="form.invalid || form.pristine || saving()">{{ saving() ? 'Saving' : 'Save changes' }}</button>
            </div>
          </form>

          <div class="side">
            <section class="area" aria-labelledby="preview">
              <h2 id="preview">What others see</h2>
              <div class="card">
                <app-avatar #pic [name]="value().firstName + ' ' + value().lastName" [src]="value().avatarUrl" [size]="72" />
                <b class="name">{{ value().firstName }} {{ value().lastName }}</b>
                @if (value().country) { <span class="place"><mat-icon aria-hidden="true">place</mat-icon>{{ value().country }}</span> }
                @if (rep()?.totalReviews) { <app-trust-level-badge [level]="u.trustLevel" /> }
                <p [class.none]="!value().bio.trim()">{{ value().bio.trim() || 'Your bio will show here.' }}</p>
              </div>
              <a class="link" [routerLink]="['/app/account/users', u.id]">Open my public page</a>
            </section>

            @if (auth.hasRole('guide')) {
              <section class="area" aria-labelledby="level">
                <h2 id="level">Trust level: {{ levelLabel() }}</h2>
                @if (repError()) {
                  <app-unavailable title="Progress unavailable" service="reputation" [error]="repError()" (retry)="loadReputation()" />
                } @else if (nextLevel()) {
                  <p class="hint">What you need for {{ nextLevel() }}</p>
                  <app-requirement-list [items]="requirements()" />
                } @else if (rep()) {
                  <p class="hint">This is the highest level. Well done!</p>
                }
                <a class="link" routerLink="/app/account/guide">See my reputation</a>
              </section>
            }
          </div>
        </div>
      </div>
    }
  `,
  styleUrls: ['../../../core/pages/home/home.scss'],
  styles: `
    .top { display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 6fr); gap: 24px 40px; align-items: center; }
    .who { display: flex; align-items: center; gap: 22px; } .who > div { min-width: 0; }
    h1 { font-size: 34px; overflow-wrap: anywhere; } .since { margin: 6px 0 0; font-size: 14px; color: #475467; } .lead { font-size: 16px; }
    .cols { display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 3fr); gap: 20px; align-items: start; }
    .side { display: flex; flex-direction: column; gap: 20px; }
    .hint { margin: 4px 0 16px; color: #475467; }
    form section + section { margin-top: 20px; padding-top: 24px; border-top: 1px solid #e1e6f0; }
    .fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 16px; } .wide { grid-column: 1 / -1; }
    .warn { color: #a83c00; } .mat-mdc-form-field-hint-end { white-space: nowrap; }
    .email { display: flex; flex-direction: column; gap: 2px; min-width: 0; font-size: 14px; } .email span { color: #475467; } .email b { font-size: 16px; font-weight: 500; overflow-wrap: anywhere; }
    .link, .email a { color: #1d4fd8; font-weight: 500; }
    .actions { display: flex; flex-wrap: wrap; justify-content: flex-end; align-items: center; gap: 8px; margin: 12px -28px -24px; padding: 14px 28px; border-radius: 0 0 14px 14px; }
    .actions.dirty { position: sticky; bottom: 0; z-index: 1; background: #fff; border-top: 1px solid #e1e6f0; } .actions span { margin-right: auto; color: #a83c00; font-weight: 500; }
    .card { display: flex; flex-direction: column; align-items: flex-start; gap: 6px; margin: 16px 0; }
    .name { margin-top: 6px; font-size: 18px; overflow-wrap: anywhere; } .place { display: inline-flex; align-items: center; gap: 4px; color: #475467; font-size: 14px; }
    .place mat-icon { width: 18px; height: 18px; font-size: 18px; }
    .card p { margin: 4px 0 0; line-height: 1.55; color: #344054; white-space: pre-line; overflow-wrap: anywhere; } .card p.none { color: #667085; }
    app-requirement-list { margin-bottom: 18px; }
    @media (max-width: 1100px) { .top, .cols { grid-template-columns: minmax(0, 1fr); } }
    @media (max-width: 600px) {
      .fields { grid-template-columns: minmax(0, 1fr); } .who { align-items: flex-start; gap: 16px; } h1 { font-size: 26px; }
      .actions { margin: 12px -20px -20px; padding: 12px 20px; } .actions span { flex: 1 1 100%; }
    }
  `,
})
export class ProfilePage {
  protected readonly store = inject(CurrentUserStore);
  protected readonly auth = inject(AuthService);
  private readonly api = inject(UsersApi);
  private readonly toast = inject(ToastService);
  protected readonly saving = signal(false);
  protected readonly levelLabel = computed(() => label(this.store.user()?.trustLevel ?? 'NEWCOMER'));
  protected readonly rep = signal<Reputation | null>(null);
  protected readonly repError = signal<unknown>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    firstName: ['', [Validators.required, Validators.pattern(/\S/)]], lastName: ['', [Validators.required, Validators.pattern(/\S/)]],
    phone: [''], country: [''], avatarUrl: ['', Validators.pattern(/^\s*https?:\/\/\S+\s*$/i)], bio: ['', Validators.maxLength(1000)],
  });
  /** What is typed right now, for the preview. */
  protected readonly value = toSignal(this.form.valueChanges.pipe(map(() => this.form.getRawValue())),
    { initialValue: this.form.getRawValue() });

  protected readonly stops = computed<(TrailStop & { key: string })[]>(() => {
    const u = this.store.user();
    return PARTS.map((p) => ({ key: p.key, label: p.label, icon: p.icon,
      ...(u?.[p.key]?.trim() ? { state: 'done' as const, text: 'Added' } : { state: 'now' as const, text: `Add your ${p.label.toLowerCase()}` }) }));
  });

  protected readonly summary = computed(() => {
    const missing = this.stops().filter((s) => s.state !== 'done').length;
    return missing ? `${missing} ${missing === 1 ? 'detail is' : 'details are'} missing from your profile.` : 'Your profile is complete.';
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
    effect(() => { if (this.store.user()) untracked(() => this.reset()); });
    effect(() => { if (this.store.id() && this.auth.hasRole('guide')) untracked(() => this.loadReputation()); });
  }

  /** Only guides have a trust level to follow. */
  loadReputation(): void {
    this.repError.set(null);
    this.api.reputation(this.store.id()!).subscribe({ next: (r) => this.rep.set(r), error: (e) => this.repError.set(e) });
  }

  /** A missing stop of the trail opens its field. */
  protected focusPart(stop: TrailStop): void {
    const key = PARTS.find((p) => p.label === stop.label)?.key;
    const field = document.getElementById(`part-${key}`);
    field?.focus({ preventScroll: true });
    field?.scrollIntoView?.({ block: 'center', behavior: 'smooth' });
  }

  reset(): void {
    const u = this.store.user();
    if (!u) return;
    this.form.reset({ firstName: u.firstName, lastName: u.lastName, phone: u.phone ?? '', country: u.country ?? '',
      avatarUrl: u.avatarUrl ?? '', bio: u.bio ?? '' });
  }

  save(): void {
    if (this.form.invalid || this.saving()) return;
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.form.disable(); // a slow save must not overwrite what is typed meanwhile
    this.api.updateMe({ firstName: v.firstName.trim(), lastName: v.lastName.trim(), phone: v.phone.trim(),
      country: v.country.trim(), avatarUrl: v.avatarUrl.trim(), bio: v.bio.trim() }).subscribe({
      next: (u) => { this.form.enable(); this.store.set(u); this.saving.set(false); this.toast.success('Profile saved'); },
      error: () => { this.form.enable(); this.saving.set(false); },
    });
  }
}
