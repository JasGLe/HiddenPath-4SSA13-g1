import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

export interface LadderStep { label: string; icon: string; color: string; hint?: string; }

/** Horizontal stepper of levels/badges: done, current (glowing) and upcoming steps. */
@Component({
  selector: 'app-level-ladder',
  imports: [MatIconModule],
  template: `
    <ol>
      @for (s of steps(); track s.label; let i = $index) {
        <li [class.done]="i < current()" [class.current]="i === current()" [style.--c]="s.color">
          <span class="node"><mat-icon>{{ i < current() ? 'check' : s.icon }}</mat-icon></span>
          <span class="name">{{ s.label }}</span>
          @if (s.hint) { <span class="hint">{{ s.hint }}</span> }
        </li>
      }
    </ol>
  `,
  styles: `
    ol { list-style: none; margin: 0; padding: 0; display: grid; grid-auto-flow: column; grid-auto-columns: 1fr; }
    li { position: relative; display: flex; flex-direction: column; align-items: center; gap: 6px; text-align: center; padding: 0 4px; }
    li:not(:first-child)::before { content: ''; position: absolute; top: 19px; right: 50%; width: 100%; height: 3px;
      background: #e4e7ec; z-index: 0; }
    li.done::before, li.current::before { background: linear-gradient(90deg, #c8d6ff, var(--c)); }
    .node { position: relative; z-index: 1; width: 40px; height: 40px; border-radius: 50%; display: grid; place-items: center;
      background: #fff; border: 2px solid #e4e7ec; color: #98a2b3; transition: transform .25s ease; }
    .node mat-icon { font-size: 20px; width: 20px; height: 20px; }
    .done .node { background: var(--c); border-color: var(--c); color: #fff; }
    .current .node { background: var(--c); border-color: #fff; color: #fff; transform: scale(1.12);
      box-shadow: 0 0 0 4px color-mix(in srgb, var(--c) 22%, transparent), 0 8px 18px -6px var(--c); }
    .name { font-size: 13px; font-weight: 600; color: #344054; }
    .current .name { color: var(--c); }
    li:not(.done):not(.current) .name { color: #98a2b3; font-weight: 500; }
    .hint { font-size: 11px; color: #98a2b3; }
    @media (max-width: 560px) { .hint { display: none; } .name { font-size: 11px; } }
  `,
})
export class LevelLadder {
  readonly steps = input.required<LadderStep[]>();
  readonly current = input(0);
}
