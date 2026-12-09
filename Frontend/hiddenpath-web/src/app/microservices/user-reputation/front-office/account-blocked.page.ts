import { Component, computed, inject } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { AuthService } from '@core/auth/auth.service';
import { CurrentUserStore } from '../data-access/current-user.store';

@Component({
  selector: 'app-account-blocked',
  imports: [MatCardModule, MatButtonModule],
  template: `
    <mat-card class="card">
      <h1>Your account is {{ status() }}</h1>
      <p>{{ status() === 'banned' ? 'Your account was banned by a moderator.' : 'Your account is suspended while reports against it are reviewed.' }}
        You can still log out. Contact support if you think this is a mistake.</p>
      <button mat-flat-button (click)="auth.logout()">Log out</button>
    </mat-card>
  `,
  styles: `:host { display: flex; justify-content: center; } .card { max-width: 520px; padding: 24px; }`,
})
export class AccountBlockedPage {
  protected readonly auth = inject(AuthService);
  private readonly store = inject(CurrentUserStore);
  protected readonly status = computed(() => (this.store.user()?.status ?? 'SUSPENDED').toLowerCase());
}
