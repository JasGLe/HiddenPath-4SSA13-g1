import { Component, input, model } from '@angular/core';

/** Clickable 1..5 stars: <app-star-input [(value)]="rating" />. */
@Component({
  selector: 'app-star-input',
  template: `
    @for (i of [1, 2, 3, 4, 5]; track i) {
      <button type="button" [class.on]="i <= value()" [attr.aria-label]="i + (i === 1 ? ' star' : ' stars')"
              [attr.aria-pressed]="i === value()" (click)="pick(i)">★</button>
    }
  `,
  host: { role: 'group', '[attr.aria-label]': 'label()', '[class.small]': 'optional()' },
  styles: `
    :host { display: flex; gap: 6px; }
    button { width: 48px; height: 48px; font-size: 26px; border: 1px solid #e4e7ec; border-radius: 14px;
      background: #fff; color: #d0d5dd; cursor: pointer; transition: transform .15s ease, background .15s ease, color .15s ease; }
    button:hover { transform: translateY(-2px) scale(1.06); }
    :host(.small) { gap: 4px; }
    :host(.small) button { width: 32px; height: 32px; font-size: 17px; border-radius: 10px; }
    button.on { color: #f5a524; background: #fff8e6; border-color: #fde3a7; }
  `,
})
export class StarInput {
  readonly value = model(5);
  readonly label = input('Rating');
  /** Optional rating: 0 = none, and clicking the current star again clears it. */
  readonly optional = input(false);

  pick(i: number): void { this.value.set(this.optional() && i === this.value() ? 0 : i); }
}
