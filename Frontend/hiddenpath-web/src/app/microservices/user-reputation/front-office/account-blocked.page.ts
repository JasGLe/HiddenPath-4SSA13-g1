import { Component, computed, inject } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { AuthService } from '@core/auth/auth.service';
import { CurrentUserStore } from '../data-access/current-user.store';

@Component({
  selector: 'app-account-blocked',
  imports: [MatIconModule, MatButtonModule],
  template: `
    <div class="ur-card card">
      <span class="ur-icon-tile big" [class]="status() === 'banned' ? 'ur-tone-rose' : 'ur-tone-amber'">
        <mat-icon>{{ status() === 'banned' ? 'block' : 'pause_circle' }}</mat-icon></span>
      <h1>Your account is {{ status() }}</h1>
      <p>{{ status() === 'banned' ? 'Your account was banned by a moderator.' : 'Your account is suspended while reports against it are reviewed.' }}
        You can still log out. Contact support if you think this is a mistake.</p>
      <button mat-flat-button (click)="auth.logout()"><mat-icon>logout</mat-icon> Log out</button>
    </div>
  `,
  styles: `
    :host { display: flex; justify-content: center; padding-top: 48px; }
    .card { max-width: 480px; padding: 36px 32px; text-align: center; display: flex; flex-direction: column; align-items: center; gap: 10px; }
    .big { width: 64px; height: 64px; border-radius: 20px; } .big mat-icon { font-size: 32px; width: 32px; height: 32px; }
    h1 { margin: 8px 0 0; font-size: 22px; } p { margin: 0 0 8px; color: #475467; line-height: 1.55; }
  `,
})
export class AccountBlockedPage {
  protected readonly auth = inject(AuthService);
  private readonly store = inject(CurrentUserStore);
  protected readonly status = computed(() => (this.store.user()?.status ?? 'SUSPENDED').toLowerCase());
}
