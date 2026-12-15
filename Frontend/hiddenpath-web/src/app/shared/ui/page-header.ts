import { Component, input } from '@angular/core';

/** Page title + optional subtitle; projected content goes on the right (actions). */
@Component({
  selector: 'app-page-header',
  template: `
    <div class="text">
      <h1>{{ title() }}</h1>
      @if (subtitle()) { <p class="muted">{{ subtitle() }}</p> }
    </div>
    <div class="actions"><ng-content /></div>
  `,
  styles: `
    :host { display: flex; flex-wrap: wrap; align-items: flex-end; gap: 12px; }
    .text { flex: 1 1 280px; }
    h1 { margin: 0; font: var(--mat-sys-headline-small); }
    p { margin: 4px 0 0; }
    .actions { display: flex; flex-wrap: wrap; gap: 8px; }
  `,
})
export class PageHeader {
  readonly title = input.required<string>();
  readonly subtitle = input<string>();
}
