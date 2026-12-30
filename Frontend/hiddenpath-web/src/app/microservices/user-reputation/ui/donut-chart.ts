import { Component, computed, input, signal, afterNextRender } from '@angular/core';

export interface DonutSlice { label: string; value: number; color: string; }

/** Dependency-free SVG donut with a legend; slices sweep in on first render. */
@Component({
  selector: 'app-donut-chart',
  template: `
    <div class="wrap">
      <svg viewBox="0 0 120 120" role="img" [attr.aria-label]="ariaLabel()">
        <circle cx="60" cy="60" [attr.r]="r" class="track" />
        @for (s of arcs(); track s.label) {
          <circle cx="60" cy="60" [attr.r]="r" class="arc" [attr.stroke]="s.color"
                  [attr.stroke-dasharray]="(shown() ? s.len : 0) + ' ' + c"
                  [attr.stroke-dashoffset]="-s.offset" />
        }
        <text x="60" y="58" class="total">{{ total() }}</text>
        <text x="60" y="74" class="caption">{{ caption() }}</text>
      </svg>
      <ul class="legend">
        @for (s of slices(); track s.label) {
          <li>
            <span class="dot" [style.background]="s.color"></span>
            <span class="name">{{ s.label }}</span>
            <span class="val">{{ s.value }}</span>
            <span class="pct">{{ total() ? ((s.value / total()) * 100).toFixed(0) : 0 }}%</span>
          </li>
        }
      </ul>
    </div>
  `,
  styles: `
    .wrap { display: flex; align-items: center; gap: 28px; flex-wrap: wrap; }
    svg { width: 168px; height: 168px; flex-shrink: 0; transform: rotate(-90deg); }
    circle { fill: none; stroke-width: 14; }
    .track { stroke: #eef0f4; }
    .arc { stroke-linecap: butt; transition: stroke-dasharray 0.9s cubic-bezier(0.2, 0.7, 0.2, 1); }
    text { transform: rotate(90deg); transform-origin: 60px 60px; text-anchor: middle; }
    .total { font-size: 22px; font-weight: 700; fill: #101828; }
    .caption { font-size: 9px; fill: #667085; letter-spacing: .04em; }
    .legend { list-style: none; margin: 0; padding: 0; flex: 1 1 180px; display: flex; flex-direction: column; gap: 10px; }
    li { display: grid; grid-template-columns: 10px 1fr auto 44px; align-items: center; gap: 10px; font-size: 14px; }
    .dot { width: 10px; height: 10px; border-radius: 3px; }
    .name { color: #344054; } .val { font-weight: 600; } .pct { color: #667085; text-align: right; font-size: 12px; }
    @media (prefers-reduced-motion: reduce) { .arc { transition: none; } }
  `,
})
export class DonutChart {
  readonly slices = input.required<DonutSlice[]>();
  readonly caption = input('total');
  readonly ariaLabel = input('Chart');
  protected readonly r = 46;
  protected readonly c = 2 * Math.PI * 46;
  protected readonly shown = signal(false);
  protected readonly total = computed(() => this.slices().reduce((n, s) => n + s.value, 0));
  protected readonly arcs = computed(() => {
    const t = this.total() || 1;
    let offset = 0;
    return this.slices().filter((s) => s.value > 0).map((s) => {
      const len = (s.value / t) * this.c;
      const arc = { ...s, len: Math.max(len - 1.5, 0.5), offset };
      offset += len;
      return arc;
    });
  });

  constructor() {
    afterNextRender(() => requestAnimationFrame(() => this.shown.set(true)));
  }
}
