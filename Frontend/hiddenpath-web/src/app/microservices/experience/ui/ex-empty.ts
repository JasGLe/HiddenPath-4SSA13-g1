import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/**
 * Empty / error state of the experience pages: same illustration, sizes and colours as the
 * user-reputation empty state (soft badge, title, sentence, projected actions such as "Retry").
 * Kept in the experience folder so this module does not depend on another service's internals.
 */
@Component({
  selector: 'app-ex-empty',
  imports: [MatIconModule],
  template: `
    <div class="art" aria-hidden="true">
      <svg viewBox="0 0 160 120">
        <ellipse cx="80" cy="104" rx="52" ry="8" fill="#eef0f4" />
        <circle cx="80" cy="56" r="44" [attr.fill]="'url(#ex-empty-' + tone() + ')'" />
        <circle cx="128" cy="24" r="6" fill="#ffd8b0" /><circle cx="30" cy="34" r="4" fill="#c9d8ff" />
        <circle cx="136" cy="70" r="3" fill="#d9cbff" />
        <defs>
          <linearGradient [attr.id]="'ex-empty-' + tone()" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" [attr.stop-color]="tone() === 'error' ? '#ffe7ec' : '#e8efff'" />
            <stop offset="1" [attr.stop-color]="tone() === 'error' ? '#fff4dc' : '#e3f7ea'" />
          </linearGradient>
        </defs>
      </svg>
      <mat-icon [class.err]="tone() === 'error'">{{ icon() }}</mat-icon>
    </div>
    <h3>{{ title() }}</h3>
    @if (message()) { <p>{{ message() }}</p> }
    <div class="actions"><ng-content /></div>
  `,
  host: { '[attr.role]': "tone() === 'error' ? 'alert' : null" },
  styles: `
    :host { display: flex; flex-direction: column; align-items: center; text-align: center; padding: 36px 20px; gap: 6px; }
    .art { position: relative; width: 160px; height: 120px; }
    svg { width: 100%; height: 100%; }
    mat-icon { position: absolute; left: 50%; top: 46%; transform: translate(-50%, -50%); font-size: 40px; width: 40px; height: 40px; color: #5b7cfa; }
    mat-icon.err { color: #b0173c; }
    h3 { margin: 8px 0 0; font-size: 17px; font-weight: 600; color: #101828; }
    p { margin: 0; max-width: 420px; color: #667085; font-size: 14px; line-height: 1.5; }
    .actions { display: flex; flex-wrap: wrap; justify-content: center; gap: 8px; margin-top: 10px; }
    .actions:empty { display: none; }
  `,
})
export class ExEmpty {
  readonly icon = input('inbox');
  readonly title = input.required<string>();
  readonly message = input<string>();
  readonly tone = input<'neutral' | 'error'>('neutral');
}
