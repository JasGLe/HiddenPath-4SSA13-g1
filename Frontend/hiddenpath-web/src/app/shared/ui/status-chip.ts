import { Component, computed, input } from '@angular/core';

export type ChipTone = 'success' | 'warning' | 'danger' | 'info' | 'neutral';

/** Small coloured pill for an enum value (status, level, badge). */
@Component({
  selector: 'app-status-chip',
  template: `{{ label() ?? value() }}`,
  host: { '[class]': 'cls()' },
  styles: `
    :host { display: inline-block; font-size: 12px; font-weight: 500; line-height: 20px; padding: 0 10px;
      border-radius: 999px; white-space: nowrap; }
    :host(.success) { background: #dcfce7; color: #166534; }
    :host(.warning) { background: #fef3c7; color: #92400e; }
    :host(.danger) { background: #fee2e2; color: #991b1b; }
    :host(.info) { background: #e0e7ff; color: #1e3a8a; }
    :host(.neutral) { background: #f3f4f6; color: #374151; }
  `,
})
export class StatusChip {
  readonly value = input.required<string>();
  readonly label = input<string>();
  readonly tone = input<ChipTone>('neutral');
  protected readonly cls = computed(() => this.tone());
}
