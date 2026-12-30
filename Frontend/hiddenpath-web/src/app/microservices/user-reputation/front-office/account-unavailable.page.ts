import { Component, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Unavailable } from '@shared/ui/unavailable';
import { CurrentUserStore } from '../data-access/current-user.store';

/** Shown by profileGuard in place of any /app/account page when the profile could not be loaded. */
@Component({
  selector: 'app-account-unavailable',
  imports: [Unavailable],
  template: `
    <div class="ur-page">
      @if (busy()) { <div class="ur-skel" style="height: 300px"></div> }
      @else { <div class="ur-card"><app-unavailable title="Your account is unavailable" service="reputation" [error]="store.loadError()" (retry)="retry()" /></div> }
    </div>
  `,
})
export class AccountUnavailablePage {
  /** Page to open once the profile loads. */
  readonly from = input('/app/account');
  protected readonly store = inject(CurrentUserStore);
  private readonly router = inject(Router);
  protected readonly busy = signal(false);

  async retry(): Promise<void> {
    this.busy.set(true);
    await this.router.navigateByUrl(this.from() || '/app/account');
    this.busy.set(false);
  }
}
