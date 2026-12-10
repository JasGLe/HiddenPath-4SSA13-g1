import { Component, computed, input } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { Reputation } from '../data-access/models';
import { StarRating } from './star-rating';

/** Average, total and one bar per star value (5 to 1). */
@Component({
  selector: 'app-rating-distribution',
  imports: [StarRating, DecimalPipe],
  template: `
    <div class="avg"><span class="big">{{ rep().averageRating | number: '1.1-1' }}</span>
      <app-star-rating [value]="rep().averageRating" /><span class="muted">{{ rep().totalReviews }} reviews</span></div>
    @for (row of rows(); track row.star) {
      <div class="row">
        <span class="star">{{ row.star }}★</span>
        <div class="track"><div class="fill" [style.width.%]="row.percent"></div></div>
        <span class="n">{{ row.count }}</span>
      </div>
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 8px; }
    .avg { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; }
    .big { font-size: 40px; font-weight: 700; }
    .row { display: flex; align-items: center; gap: 10px; font-size: 13px; }
    .star { width: 28px; } .n { width: 28px; text-align: right; color: var(--mat-sys-on-surface-variant); }
    .track { flex: 1; height: 10px; border-radius: 5px; background: var(--mat-sys-surface-container-high); }
    .fill { height: 10px; border-radius: 5px; background: var(--mat-sys-tertiary); }
  `,
})
export class RatingDistribution {
  readonly rep = input.required<Reputation>();
  protected readonly rows = computed(() => {
    const r = this.rep();
    return [5, 4, 3, 2, 1].map((star) => {
      const count = Number(r.distribution?.[star] ?? 0);
      return { star, count, percent: r.totalReviews ? (count / r.totalReviews) * 100 : 0 };
    });
  });
}
