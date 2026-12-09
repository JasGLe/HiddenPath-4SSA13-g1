import { Component, computed, input } from '@angular/core';
import { StatusChip } from '@shared/ui/status-chip';
import { label } from '../data-access/levels';
import { TravelerBadge, TrustLevel } from '../data-access/models';

/** Guide trust level chip. Exported for other services (e.g. guide cards on experiences). */
@Component({
  selector: 'app-trust-level-badge',
  imports: [StatusChip],
  template: `<app-status-chip [value]="level()" [label]="text()" [tone]="level() === 'NEWCOMER' ? 'neutral' : 'info'" />`,
})
export class TrustLevelBadge {
  readonly level = input.required<TrustLevel>();
  protected readonly text = computed(() => label(this.level()));
}

@Component({
  selector: 'app-traveler-badge',
  imports: [StatusChip],
  template: `<app-status-chip [value]="badge()" [label]="text()" [tone]="badge() === 'NEW_TRAVELER' ? 'neutral' : 'info'" />`,
})
export class TravelerBadgeChip {
  readonly badge = input.required<TravelerBadge>();
  protected readonly text = computed(() => label(this.badge()));
}
