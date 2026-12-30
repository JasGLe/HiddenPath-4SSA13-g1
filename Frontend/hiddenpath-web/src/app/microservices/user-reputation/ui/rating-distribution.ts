import { Component, computed, input } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { Reputation } from '../data-access/models';
import { StarRating } from './star-rating';

/** Average, total and one bar per star value (5 to 1). */
@Component({
  selector: 'app-rating-distribution',
  imports: [StarRating, DecimalPipe],
  template: `
    <div class="avg">
      <span class="big">{{ rep().averageRating | number: '1.1-1' }}</span>
      <div class="meta">
        <app-star-rating [value]="rep().averageRating" />
        <span class="ur-muted">{{ rep().totalReviews }} review{{ rep().totalReviews === 1 ? '' : 's' }}</span>
      </div>
    </div>
    @for (row of rows(); track row.star) {
      <div class="row">
        <span class="star">{{ row.star }} <span class="s">★</span></span>
        <div class="track"><div class="fill" [style.width.%]="row.percent"></div></div>
        <span class="n">{{ row.count }}</span>
      </div>
    }
    @if (details().length) {
      <div class="details">
        @for (d of details(); track d.label) {
          <div><span>{{ d.label }}</span><span><app-star-rating [value]="d.value" /> {{ d.value | number: '1.1-1' }}</span></div>
        }
      </div>
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 10px; }
    .avg { display: flex; align-items: center; gap: 14px; margin-bottom: 6px; }
    .big { font-size: 44px; font-weight: 700; letter-spacing: -0.03em; color: #101828; line-height: 1; }
    .meta { display: flex; flex-direction: column; gap: 2px; font-size: 18px; }
    .row { display: grid; grid-template-columns: 34px 1fr 28px; align-items: center; gap: 10px; font-size: 13px; }
    .star { color: #344054; font-weight: 500; } .s { color: #f5a524; }
    .n { text-align: right; color: #667085; }
    .track { height: 8px; border-radius: 999px; background: #f2f4f7; overflow: hidden; }
    .details { display: flex; flex-direction: column; gap: 6px; margin-top: 8px; padding-top: 12px; border-top: 1px solid #eef0f4; font-size: 14px; color: #344054; }
    .details div { display: flex; justify-content: space-between; }
    .fill { height: 100%; border-radius: 999px; background: linear-gradient(90deg, #ffc94d, #f59e0b);
      transition: width .8s cubic-bezier(0.2, 0.7, 0.2, 1); }
  `,
})
export class RatingDistribution {
  readonly rep = input.required<Reputation>();
  protected readonly details = computed(() => {
    const d = this.rep().details;
    return [
      { label: 'Communication', value: d?.communication ?? 0 }, { label: 'Safety', value: d?.safety ?? 0 },
      { label: 'Authenticity', value: d?.authenticity ?? 0 },
    ].filter((x) => x.value > 0);
  });
  protected readonly rows = computed(() => {
    const r = this.rep();
    return [5, 4, 3, 2, 1].map((star) => {
      const count = Number(r.distribution?.[star] ?? 0);
      return { star, count, percent: r.totalReviews ? (count / r.totalReviews) * 100 : 0 };
    });
  });
}
