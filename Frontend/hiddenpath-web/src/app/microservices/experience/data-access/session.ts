import { inject, Injectable } from '@angular/core';
import Keycloak from 'keycloak-js';

/**
 * Identity used by the experience pages: the Keycloak "sub" claim, i.e. the same value the
 * backend stores as Experience.guideId (it never trusts a guideId sent by the browser).
 */
@Injectable({ providedIn: 'root' })
export class ExperienceSession {
  private readonly keycloak = inject(Keycloak);

  userId(): string | null {
    return (this.keycloak.tokenParsed?.sub as string | undefined) ?? null;
  }

  roles(): string[] {
    return this.keycloak.tokenParsed?.['realm_access']?.roles ?? [];
  }

  isAdmin(): boolean {
    return this.roles().includes('admin');
  }

  isGuide(): boolean {
    return this.roles().includes('guide');
  }

  owns(guideId: string | null | undefined): boolean {
    const me = this.userId();
    return !!me && !!guideId && me.toLowerCase() === guideId.toLowerCase();
  }

  canManage(guideId: string | null | undefined): boolean {
    return this.isAdmin() || this.owns(guideId);
  }

  login(): void {
    void this.keycloak.login({ redirectUri: window.location.href });
  }
}
