import { Component, computed, input, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { ReputationPoint } from '../data-access/models';
import { label } from '../data-access/levels';
import { TRUST_LEVEL_COLORS } from './level-badges';

const pct = (v: number) => Math.round(v * 100) / 100;
/** 1 to 5 stars, from the bottom to the top of the plot. */
const y = (rating: number) => pct(((5 - rating) / 4) * 100);

/** Average rating as a step line (it holds until the next change), with the trust levels underneath on the same time axis. */
@Component({
  selector: 'app-reputation-history',
  imports: [DatePipe, DecimalPipe],
  template: `
    @if (current(); as c) {
      <p class="read" aria-live="polite">
        <b>{{ c.averageRating === null ? 'No rating' : (c.averageRating | number: '1.1-2') + ' ★' }}</b>
        <span>{{ pretty(c.trustLevel) }} · {{ c.totalReviews }} review{{ c.totalReviews === 1 ? '' : 's' }} · since {{ c.recordedAt | date: 'd MMM y, HH:mm' }}</span>
      </p>
      <div class="chart">
        <div class="plot" role="img" aria-label="Average rating over time" (pointermove)="hover($event)" (pointerleave)="active.set(null)">
          @for (t of [5, 4, 3, 2, 1]; track t) { <div class="line" [style.top.%]="yOf(t)"><span>{{ t }}</span></div> }
          <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true"><path [attr.d]="path()" /></svg>
          @if (active() !== null) { <div class="cross" [style.left.%]="xs()[active()!]"></div> }
          @if (c.averageRating !== null) { <div class="dot" [style.left.%]="xs()[index()]" [style.top.%]="yOf(c.averageRating)"></div> }
        </div>
        <div class="levels" aria-hidden="true">
          @for (l of levels(); track $index) {
            <div class="lv" [style.left.%]="l.from" [style.width.%]="l.width" [style.border-color]="l.color" [title]="l.name">{{ l.width >= 20 ? l.name : '' }}</div>
          }
        </div>
        <div class="axis ur-muted"><span>{{ points()[0].recordedAt | date: 'd MMM y' }}</span><span>Today</span></div>
      </div>
      <details>
        <summary>Show as a table</summary>
        <div class="scroll"><table>
          <thead><tr><th>Date</th><th>Average</th><th>Reviews</th><th>Trust level</th></tr></thead>
          <tbody>
            @for (p of points(); track $index) {
              <tr><td>{{ p.recordedAt | date: 'd MMM y, HH:mm' }}</td><td>{{ p.averageRating === null ? 'None' : (p.averageRating | number: '1.1-2') }}</td>
                <td>{{ p.totalReviews }}</td><td>{{ pretty(p.trustLevel) }}</td></tr>
            }
          </tbody>
        </table></div>
      </details>
    } @else {
      <p class="ur-muted">Nothing recorded yet. The history starts with the next change of rating or trust level.</p>
    }
  `,
  styles: `
    .read { display: flex; align-items: baseline; flex-wrap: wrap; gap: 4px 10px; margin: 0 0 16px; color: #475467; font-size: 14px; }
    .read b { font-size: 20px; color: #101828; }
    .chart { padding-left: 22px; padding-right: 6px; }
    .plot { position: relative; height: 170px; touch-action: pan-y; }
    .line { position: absolute; left: 0; right: 0; border-top: 1px solid #eef0f4; }
    .line span { position: absolute; left: -22px; top: -9px; font-size: 12px; line-height: 18px; color: #667085; }
    svg { position: absolute; inset: 0; width: 100%; height: 100%; overflow: visible; }
    path { fill: none; stroke: #2f6bff; stroke-width: 2px; stroke-linejoin: round; stroke-linecap: round; vector-effect: non-scaling-stroke; }
    .cross { position: absolute; top: 0; bottom: 0; border-left: 1px solid #98a2b3; pointer-events: none; }
    .dot { position: absolute; width: 10px; height: 10px; margin: -7px 0 0 -7px; border-radius: 50%; background: #2f6bff; border: 2px solid #fff; pointer-events: none; }
    .levels { position: relative; height: 26px; margin-top: 14px; }
    .lv { position: absolute; top: 0; box-sizing: border-box; border-top: 4px solid; padding-top: 3px; font-size: 12px; color: #475467; white-space: nowrap; overflow: hidden; }
    .axis { display: flex; justify-content: space-between; font-size: 12px; margin-top: 4px; }
    details { margin-top: 14px; font-size: 13px; color: #475467; } summary { cursor: pointer; }
    .scroll { max-height: 260px; overflow: auto; } table { width: 100%; border-collapse: collapse; margin-top: 8px; }
    th, td { text-align: left; padding: 6px 8px 6px 0; border-bottom: 1px solid #eef0f4; } th { color: #667085; font-weight: 500; }
  `,
})
export class ReputationHistory {
  /** Oldest first. */
  readonly points = input.required<ReputationPoint[]>();
  protected readonly active = signal<number | null>(null);
  protected readonly pretty = label;
  protected readonly yOf = y;
  protected readonly index = computed(() => this.active() ?? this.points().length - 1);
  protected readonly current = computed(() => this.points()[this.index()]);

  /** Position of each point between the first one and now. */
  protected readonly xs = computed(() => {
    const times = this.points().map((p) => new Date(p.recordedAt).getTime());
    const span = Math.max(Date.now() - times[0], 1);
    return times.map((t) => pct(Math.min((t - times[0]) / span, 1) * 100));
  });

  /** Steps; a gap while the guide had no review. */
  protected readonly path = computed(() => {
    let d = '', drawing = false;
    this.points().forEach((p, i) => {
      if (p.averageRating === null) { drawing = false; return; }
      d += `${drawing ? 'L' : 'M'}${this.xs()[i]} ${y(p.averageRating)}H${this.xs()[i + 1] ?? 100}`;
      drawing = true;
    });
    return d;
  });

  protected readonly levels = computed(() => {
    const out: { name: string; color: string; from: number; width: number }[] = [];
    this.points().forEach((p, i) => {
      const from = this.xs()[i], width = (this.xs()[i + 1] ?? 100) - from, last = out[out.length - 1];
      if (last?.name === label(p.trustLevel)) last.width += width;
      else out.push({ name: label(p.trustLevel), color: TRUST_LEVEL_COLORS[p.trustLevel], from, width });
    });
    return out;
  });

  /** The point in force at the pointer's position. */
  protected hover(e: PointerEvent): void {
    const box = (e.currentTarget as HTMLElement).getBoundingClientRect();
    const x = ((e.clientX - box.left) / box.width) * 100;
    this.active.set(Math.max(0, this.xs().filter((v) => v <= x).length - 1));
  }
}
