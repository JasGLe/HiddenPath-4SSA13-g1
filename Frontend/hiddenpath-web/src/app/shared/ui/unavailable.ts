import { Component, computed, effect, input, output } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { isOutage, isPaused, isServiceGone } from '@core/http/outage';
import { EmptyIllustration } from './empty-illustration';

const AUTO_RETRY_MS = 6000;

/**
 * What a page shows instead of its content when it could not be loaded, with Try again.
 * <app-unavailable title="Users unavailable" service="reputation" [error]="error()" (retry)="load()" />
 */
@Component({
  selector: 'app-unavailable',
  imports: [MatButtonModule, MatIconModule, EmptyIllustration],
  template: `
    <app-empty role="alert" [icon]="outage() ? 'cloud_off' : 'error_outline'" [title]="title()" [message]="message()">
      <button mat-stroked-button type="button" (click)="retry.emit()"><mat-icon>refresh</mat-icon> Try again</button>
    </app-empty>
  `,
  styles: `:host { display: block; }`,
})
export class Unavailable {
  readonly title = input.required<string>();
  /** Service the page calls, as the user reads it: "reputation" -> "The reputation service cannot be reached". */
  readonly service = input.required<string>();
  /** Service needed behind it, named instead unless the called one is itself gone. */
  readonly needs = input<string>();
  readonly error = input<unknown>(null);
  readonly retry = output<void>();

  protected readonly outage = computed(() => isOutage(this.error()));
  private readonly paused = computed(() => isPaused(this.error()) && !this.needs());

  protected readonly message = computed(() => {
    const err = this.error();
    if (err instanceof HttpErrorResponse && err.status === 0) {
      return 'HiddenPath cannot be reached right now. Check your connection, then try again.';
    }
    if (err instanceof HttpErrorResponse && err.status === 404) {
      return 'It does not exist, or it was removed.';
    }
    if (!this.outage()) {
      return 'It could not be loaded. Please try again.';
    }
    const name = isServiceGone(err) ? this.service() : this.needs() ?? this.service();
    return `The ${name} service cannot be reached right now. `
      + (this.paused() ? 'Trying again in a few seconds.' : 'Please try again in a moment.');
  });

  constructor() {
    // The gateway tests the service again 15 s after an outage: no need to wait for a click.
    effect((onCleanup) => {
      this.error();
      if (!this.paused()) return;
      const t = setTimeout(() => this.retry.emit(), AUTO_RETRY_MS);
      onCleanup(() => clearTimeout(t));
    });
  }
}
