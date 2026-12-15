import { Component, effect, input, signal, untracked } from '@angular/core';

@Component({
  selector: 'app-count-up',
  template: `{{ display() }}`,
  styles: `:host { font-variant-numeric: tabular-nums; }`,
})
export class CountUp {
  readonly target = input.required<number>();
  readonly duration = input(800);
  protected readonly display = signal(0);
  private readonly reduced =
    typeof matchMedia !== 'undefined' && matchMedia('(prefers-reduced-motion: reduce)').matches;

  constructor() {
    effect(() => {
      const target = this.target();
      const ms = this.duration();
      if (this.reduced || ms <= 0) {
        untracked(() => this.display.set(target));
        return;
      }
      untracked(() => {
        const start = performance.now();
        const step = () => {
          const p = Math.min((performance.now() - start) / ms, 1);
          this.display.set(Math.round((1 - Math.pow(1 - p, 3)) * target));
          if (p < 1) requestAnimationFrame(step);
        };
        requestAnimationFrame(step);
      });
    });
  }
}
