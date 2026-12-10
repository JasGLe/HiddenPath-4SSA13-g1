import { Component, computed, input } from '@angular/core';

/** Read-only stars, e.g. <app-star-rating [value]="4.3" />. */
@Component({
  selector: 'app-star-rating',
  template: `@for (s of stars(); track $index) {<span [class.on]="s">★</span>}`,
  host: { role: 'img', '[attr.aria-label]': 'value() + " out of 5"' },
  styles: `:host { color: var(--mat-sys-outline-variant); letter-spacing: 1px; white-space: nowrap; } .on { color: var(--mat-sys-tertiary); }`,
})
export class StarRating {
  readonly value = input.required<number>();
  protected readonly stars = computed(() => [1, 2, 3, 4, 5].map((i) => i <= Math.round(this.value())));
}
