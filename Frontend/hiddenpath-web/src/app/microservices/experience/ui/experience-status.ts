import { Component, computed, input } from '@angular/core';
import { STATUS_LABEL } from '../data-access/status';
import { ExperienceStatus } from '../data-access/models';

/**
 * Coloured pill for an experience status (one colour per status, see .ex-status-* in _ex-theme.scss).
 * Reusable by other services. `floating` lays it over a photo (top right).
 */
@Component({
  selector: 'app-experience-status',
  template: `<span [class]="cls()">{{ label() }}</span>`,
})
export class ExperienceStatusChip {
  readonly status = input.required<ExperienceStatus>();
  readonly floating = input(false);
  protected readonly label = computed(() => STATUS_LABEL[this.status()] ?? this.status());
  protected readonly cls = computed(() =>
    `ex-status ex-status-${this.status()}${this.floating() ? ' ex-status-float' : ''}`);
}
