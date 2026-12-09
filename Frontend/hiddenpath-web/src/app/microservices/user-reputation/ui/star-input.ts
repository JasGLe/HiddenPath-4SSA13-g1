import { Component, model } from '@angular/core';

/** Clickable 1..5 stars: <app-star-input [(value)]="rating" />. */
@Component({
  selector: 'app-star-input',
  template: `
    @for (i of [1, 2, 3, 4, 5]; track i) {
      <button type="button" [class.on]="i <= value()" [attr.aria-label]="i + (i === 1 ? ' star' : ' stars')"
              [attr.aria-pressed]="i === value()" (click)="value.set(i)">★</button>
    }
  `,
  host: { role: 'group', 'aria-label': 'Rating' },
  styles: `
    :host { display: flex; gap: 6px; }
    button { width: 44px; height: 44px; font-size: 24px; border: 1px solid var(--mat-sys-outline-variant); border-radius: 8px;
      background: var(--mat-sys-surface); color: var(--mat-sys-outline-variant); cursor: pointer; }
    button.on { color: #b45309; }
  `,
})
export class StarInput {
  readonly value = model(5);
}
