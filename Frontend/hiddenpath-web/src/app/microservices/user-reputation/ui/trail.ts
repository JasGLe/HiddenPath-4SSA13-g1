import { Component, computed, input, output } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/** now = waiting for someone, todo = comes later. */
export interface TrailStop { label: string; text: string; icon: string; state: 'done' | 'now' | 'todo' | 'bad'; }

/** Steps drawn as the stops of a trail, like on the home pages. With [pickable], unfinished stops are buttons. */
@Component({
  selector: 'app-trail',
  imports: [MatIconModule],
  template: `
    <svg viewBox="0 0 100 40" preserveAspectRatio="none" aria-hidden="true"><path [attr.d]="path()" /></svg>
    <ol [style.--n]="stops().length">
      @for (s of stops(); track s.label) {
        <li [class]="s.state" [attr.aria-current]="!pickable() && s.state === 'now' ? 'step' : null">
          @if (pickable() && s.state !== 'done') {
            <button type="button" (click)="pick.emit(s)">
              <span class="mark"><mat-icon aria-hidden="true">{{ s.icon }}</mat-icon></span><b>{{ s.label }}</b><span class="text">{{ s.text }}</span></button>
          } @else {
            <span class="mark"><mat-icon aria-hidden="true">{{ s.state === 'done' ? 'check' : s.icon }}</mat-icon></span><b>{{ s.label }}</b><span class="text">{{ s.text }}</span>
          }
        </li>
      }
    </ol>
  `,
  styles: `
    :host { position: relative; display: block; }
    svg { position: absolute; left: 0; top: 0; width: 100%; height: 100px; }
    path { fill: none; stroke: #ea5a0c; stroke-width: 3px; stroke-dasharray: 2 9; stroke-linecap: round; vector-effect: non-scaling-stroke; }
    ol { position: relative; list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(var(--n), 1fr); min-height: 160px; align-items: start; }
    li, button { display: flex; flex-direction: column; align-items: center; gap: 2px; text-align: center; color: #101828; }
    li { padding: 0 6px; margin-top: -4px; } li:nth-child(even) { margin-top: 56px; }
    button { padding: 0; border: 0; border-radius: 12px; background: none; font: inherit; cursor: pointer; }
    button:focus-visible { outline: 3px solid #2f6bff; outline-offset: 4px; }
    .mark { position: relative; display: grid; place-items: center; flex: none; width: 48px; height: 48px; box-sizing: border-box; margin-bottom: 6px; border-radius: 50%;
      border: 3px solid #fff; background: #fff; color: #5b6b8c; box-shadow: 0 2px 8px rgba(23, 49, 125, .22); transition: transform .15s ease; }
    .done .mark { color: #12804a; } .now .mark { background: #c94a05; color: #fff; } .bad .mark { background: #b3261e; color: #fff; }
    button:hover .mark { transform: scale(1.08); } button:hover b { text-decoration: underline; text-underline-offset: 3px; }
    b { font-size: 15px; font-weight: 600; } .text { font-size: 13px; color: #475467; }
    .now .text { color: #a83c00; font-weight: 500; } .bad .text { color: #b3261e; font-weight: 500; }
    @media (max-width: 700px) {
      svg { display: none; } ol { grid-template-columns: 1fr; gap: 12px; min-height: 0; }
      ol::before { content: ''; position: absolute; left: 22px; top: 20px; bottom: 20px; border-left: 3px dotted #ea5a0c; }
      li, li:nth-child(even) { margin: 0; padding: 0; }
      li:not(:has(button)), button { display: grid; grid-template-columns: 48px 1fr; column-gap: 14px; text-align: left; justify-items: start; }
      li:has(button) { align-items: stretch; }
      .mark { grid-row: span 2; margin: 0; } b { align-self: end; }
    }
  `,
})
export class Trail {
  readonly stops = input.required<TrailStop[]>();
  readonly pickable = input(false);
  readonly pick = output<TrailStop>();

  /** One curve through the middle of every stop, high and low in turn. */
  protected readonly path = computed(() => {
    const n = this.stops().length, step = 100 / n;
    const y = (i: number) => (i % 2 ? 32 : 8);
    let d = `M0 26C${step / 5} 26 ${step / 4} 8 ${step / 2} 8`;
    for (let i = 1; i < n; i++) {
      const x = step * (i + 0.5);
      d += `C${x - step / 2} ${y(i - 1)} ${x - step / 2} ${y(i)} ${x} ${y(i)}`;
    }
    return `${d}S${100 - step / 5} 20 100 20`;
  });
}
