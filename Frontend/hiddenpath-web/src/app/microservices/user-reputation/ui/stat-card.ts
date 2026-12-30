import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { CountUp } from './count-up';

export type Tone = 'blue' | 'green' | 'amber' | 'violet' | 'orange' | 'rose' | 'slate';

/** KPI tile: tinted icon, animated number, label and an optional hint. Clickable when a link is given. */
@Component({
  selector: 'app-stat-card',
  imports: [RouterLink, MatIconModule, CountUp],
  template: `
    <a class="tile ur-card ur-lift" [class]="'ur-tone-' + tone()" [routerLink]="link()" [queryParams]="queryParams()"
       [class.static]="!link()">
      <div class="top">
        <span class="ur-icon-tile"><mat-icon>{{ icon() }}</mat-icon></span>
        @if (link()) { <mat-icon class="go">arrow_outward</mat-icon> }
      </div>
      <div class="value">
        @if (text() !== undefined) { {{ text() }} } @else { <app-count-up [target]="value()" /> }
      </div>
      <div class="label">{{ label() }}</div>
      @if (hint()) { <div class="hint">{{ hint() }}</div> }
      <span class="bar"></span>
    </a>
  `,
  styles: `
    :host { display: block; }
    .tile { position: relative; display: flex; flex-direction: column; gap: 4px; padding: 18px 20px 20px; text-decoration: none;
      color: inherit; overflow: hidden; height: 100%; box-sizing: border-box; }
    .tile.static { pointer-events: none; }
    .top { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 10px; }
    .go { color: #98a2b3; font-size: 18px; width: 18px; height: 18px; transition: transform .2s ease, color .2s ease; }
    .tile:hover .go { color: var(--tone); transform: translate(2px, -2px); }
    .value { font-size: 30px; font-weight: 700; letter-spacing: -0.02em; line-height: 1.1; color: var(--ur-ink); }
    .label { font-size: 13px; font-weight: 500; color: var(--ur-muted); }
    .hint { font-size: 12px; color: var(--tone); font-weight: 600; margin-top: 2px; }
    .bar { position: absolute; left: 0; right: 0; bottom: 0; height: 3px; background: var(--tone); opacity: .0; transition: opacity .2s ease; }
    .tile:hover .bar { opacity: .9; }
  `,
})
export class StatCard {
  readonly icon = input.required<string>();
  readonly label = input.required<string>();
  readonly value = input(0);
  /** Shown instead of the animated number, e.g. "92 %" or "–". */
  readonly text = input<string>();
  readonly tone = input<Tone>('blue');
  readonly hint = input<string>();
  readonly link = input<string | null>(null);
  readonly queryParams = input<Record<string, string> | null>(null);
}
