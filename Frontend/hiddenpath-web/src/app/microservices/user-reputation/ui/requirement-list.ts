import { Component, input } from '@angular/core';
import { DecimalPipe, PercentPipe } from '@angular/common';
import { MatIconModule } from '@angular/material/icon';
import { Requirement } from '../data-access/levels';

/** Progress bars toward the next trust level or traveler badge. */
@Component({
  selector: 'app-requirement-list',
  imports: [MatIconModule, DecimalPipe, PercentPipe],
  template: `
    @for (r of items(); track r.label) {
      <div class="line">
        <span>{{ r.label }}</span>
        <span class="muted">
          @switch (r.format) {
            @case ('percent') { {{ r.current | percent }} / {{ r.target | percent }} }
            @case ('rating') { {{ r.current | number: '1.1-1' }} / {{ r.target | number: '1.1-1' }} }
            @default { {{ r.current }} / {{ r.target }} }
          }
          @if (r.met) { <mat-icon class="ok" aria-label="done">check_circle</mat-icon> }
        </span>
      </div>
      <div class="track"><div class="fill" [class.met]="r.met" [style.width.%]="r.percent"></div></div>
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 6px; font-size: 14px; }
    .line { display: flex; justify-content: space-between; align-items: center; margin-top: 8px; color: #344054; font-weight: 500; }
    .muted { display: inline-flex; align-items: center; gap: 4px; color: #667085; font-weight: 400; font-size: 13px; }
    .ok { font-size: 18px; width: 18px; height: 18px; color: #12a150; }
    .track { height: 8px; border-radius: 999px; background: #eef0f4; overflow: hidden; }
    .fill { height: 100%; border-radius: 999px; background: linear-gradient(90deg, #6d9bff, #7a4cf0);
      transition: width .8s cubic-bezier(0.2, 0.7, 0.2, 1); }
    .fill.met { background: linear-gradient(90deg, #4ade80, #12a150); }
  `,
})
export class RequirementList {
  readonly items = input.required<Requirement[]>();
}
