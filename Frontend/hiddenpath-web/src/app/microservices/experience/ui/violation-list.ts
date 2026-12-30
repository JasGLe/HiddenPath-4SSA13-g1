import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/** Shape shared by the moderation report (experience-service) and the rejection details (notification-service). */
export interface Finding {
  rule: string;
  severity: string;
  field?: string | null;
  message: string;
  suggestion?: string | null;
}

/** Moderation findings: blocking ones in rose, warnings in amber, each with its suggested fix. */
@Component({
  selector: 'app-violation-list',
  imports: [MatIconModule],
  template: `
    <ul class="vl" aria-label="Moderation findings">
      @for (v of findings(); track v.rule + v.message) {
        <li class="vl-item" [class.vl-blocking]="v.severity === 'BLOCKING'">
          <mat-icon aria-hidden="true">{{ v.severity === 'BLOCKING' ? 'block' : 'warning_amber' }}</mat-icon>
          <div>
            <span class="vl-tag">{{ v.severity === 'BLOCKING' ? 'Blocking' : 'Warning' }}</span>
            <span class="vl-message">{{ v.message }}</span>
            @if (v.suggestion) { <p class="vl-fix"><strong>How to fix:</strong> {{ v.suggestion }}</p> }
          </div>
        </li>
      }
    </ul>
  `,
  styles: `
    .vl { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
    .vl-item { display: flex; gap: 10px; align-items: flex-start; padding: 10px 12px; border-radius: 12px;
      background: var(--ex-amber-soft); color: var(--ex-amber-ink); font-size: 14px; line-height: 1.5; }
    .vl-item.vl-blocking { background: var(--ex-rose-soft); color: var(--ex-rose-ink); }
    .vl-item .mat-icon { font-size: 20px; width: 20px; height: 20px; flex-shrink: 0; margin-top: 1px; }
    .vl-tag { display: inline-block; margin-right: 8px; font-size: 11px; font-weight: 700; letter-spacing: 0.05em; text-transform: uppercase; }
    .vl-message { color: var(--ex-ink); }
    .vl-fix { margin: 2px 0 0; color: #344054; }
  `,
})
export class ViolationList {
  readonly findings = input.required<readonly Finding[]>();
}
