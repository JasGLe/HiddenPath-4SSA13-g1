import { HttpErrorResponse } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { UsersApi } from './users.api';
import { User } from './models';

export type ProfileState = 'ok' | 'missing' | 'blocked';

/** The logged-in user's HiddenPath profile (GET /api/users/me), loaded once and shared. */
@Injectable({ providedIn: 'root' })
export class CurrentUserStore {
  private readonly api = inject(UsersApi);
  private readonly _user = signal<User | null>(null);
  private loading: Promise<ProfileState> | null = null;

  /** Why the last load() failed, for the unavailable page. */
  readonly loadError = signal<unknown>(null);
  readonly user = this._user.asReadonly();
  readonly id = computed(() => this._user()?.id ?? null);

  /** Loads /me once. 'missing' = no profile yet (404), 'blocked' = SUSPENDED or BANNED. */
  load(force = false): Promise<ProfileState> {
    if (force || !this.loading) {
      this.loading = firstValueFrom(this.api.me())
        .then((u) => {
          this._user.set(u);
          return u.status === 'ACTIVE' ? 'ok' as const : 'blocked' as const;
        })
        .catch((e: HttpErrorResponse) => {
          this.loading = null;
          if (e.status === 404) {
            this._user.set(null);
            return 'missing' as const;
          }
          this.loadError.set(e);
          throw e;
        });
    }
    return this.loading;
  }

  set(user: User): void {
    this._user.set(user);
    this.loading = Promise.resolve(user.status === 'ACTIVE' ? 'ok' : 'blocked');
  }
}
