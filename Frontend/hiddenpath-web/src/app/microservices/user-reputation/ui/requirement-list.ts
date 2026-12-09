import { Component, input } from '@angular/core';
import { DecimalPipe, PercentPipe } from '@angular/common';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatIconModule } from '@angular/material/icon';
import { Requirement } from '../data-access/levels';

/** Progress bars toward the next trust level or traveler badge. */
@Component({
  selector: 'app-requirement-list',
  imports: [MatProgressBarModule, MatIconModule, DecimalPipe, PercentPipe],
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
      <mat-progress-bar mode="determinate" [value]="r.percent" />
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 6px; font-size: 14px; }
    .line { display: flex; justify-content: space-between; align-items: center; margin-top: 6px; }
    .muted { display: inline-flex; align-items: center; gap: 4px; }
    .ok { font-size: 18px; width: 18px; height: 18px; color: #166534; }
  `,
})
export class RequirementList {
  readonly items = input.required<Requirement[]>();
}
