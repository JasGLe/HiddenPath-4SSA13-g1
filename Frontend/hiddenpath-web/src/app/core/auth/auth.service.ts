import { computed, effect, inject, Injectable, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { KEYCLOAK_EVENT_SIGNAL, KeycloakEventType } from 'keycloak-angular';

export type AppRole = 'admin' | 'guide' | 'traveler';

/** Read-only view of the Keycloak session for components and guards. */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = inject(Keycloak);
  private readonly events = inject(KEYCLOAK_EVENT_SIGNAL);
  private readonly tick = signal(0);

  constructor() {
    effect(() => {
      const e = this.events();
      if (e.type === KeycloakEventType.Ready || e.type === KeycloakEventType.AuthSuccess
          || e.type === KeycloakEventType.AuthLogout || e.type === KeycloakEventType.AuthRefreshSuccess) {
        this.tick.update((n) => n + 1);
      }
    });
  }

  readonly authenticated = computed(() => (this.tick(), !!this.keycloak.authenticated));
  readonly roles = computed<string[]>(() => (this.tick(), this.keycloak.tokenParsed?.['realm_access']?.roles ?? []));
  readonly displayName = computed(() => {
    this.tick();
    const t = this.keycloak.tokenParsed;
    return (t?.['name'] as string) ?? (t?.['preferred_username'] as string) ?? '';
  });

  hasRole(role: AppRole): boolean {
    return this.roles().includes(role);
  }

  hasAnyRole(roles: readonly string[]): boolean {
    return roles.length === 0 || roles.some((r) => this.roles().includes(r));
  }

  login(redirectPath = '/'): Promise<void> {
    return this.keycloak.login({ redirectUri: window.location.origin + redirectPath });
  }

  logout(): Promise<void> {
    return this.keycloak.logout({ redirectUri: window.location.origin });
  }

  accountUrl(): string {
    return this.keycloak.createAccountUrl();
  }
}
