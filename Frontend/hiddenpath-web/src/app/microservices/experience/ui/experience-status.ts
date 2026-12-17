import { Component, computed, input } from '@angular/core';
import { StatusChip } from '@shared/ui/status-chip';
import { STATUS_TONE } from '../data-access/status';
import { ExperienceStatus } from '../data-access/models';

/** Coloured pill for an experience status. Reusable by other services. */
@Component({
  selector: 'app-experience-status',
  imports: [StatusChip],
  template: `<app-status-chip [value]="status()" [label]="label()" [tone]="tone()" />`,
})
export class ExperienceStatusChip {
  readonly status = input.required<ExperienceStatus>();
  protected readonly tone = computed(() => STATUS_TONE[this.status()] ?? 'neutral');
  protected readonly label = computed(() => this.status().replaceAll('_', ' ').toLowerCase());
}