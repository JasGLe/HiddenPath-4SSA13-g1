import { Component, computed, input } from '@angular/core';
import { label } from '../data-access/levels';
import { TravelerBadge, TrustLevel } from '../data-access/models';

/** Guide trust level chip with distinct color per level. Exported for other services. */
@Component({
  selector: 'app-trust-level-badge',
  template: `<span [class]="'badge level-' + level()">{{ text() }}</span>`,
  styles: `
    .badge { display: inline-block; font-size: 12px; font-weight: 600; line-height: 20px; padding: 0 10px; border-radius: 999px; white-space: nowrap; }
    .level-NEWCOMER { background: #f3f4f6; color: #374151; }
    .level-BRONZE { background: #fef3c7; color: #92400e; }
    .level-SILVER { background: #e0e7ff; color: #3730a3; }
    .level-GOLD { background: #fef9c3; color: #854d0e; }
    .level-PLATINUM { background: #dcfce7; color: #166534; }
    @media (prefers-color-scheme: dark) {
      .level-NEWCOMER { background: #374151; color: #d1d5db; }
      .level-BRONZE { background: #78350f; color: #fde68a; }
      .level-SILVER { background: #312e81; color: #c7d2fe; }
      .level-GOLD { background: #713f12; color: #fef08a; }
      .level-PLATINUM { background: #14532d; color: #bbf7d0; }
    }
  `,
})
export class TrustLevelBadge {
  readonly level = input.required<TrustLevel>();
  protected readonly text = computed(() => label(this.level()));
}

@Component({
  selector: 'app-traveler-badge',
  template: `<span [class]="'badge badge-' + badge()">{{ text() }}</span>`,
  styles: `
    .badge { display: inline-block; font-size: 12px; font-weight: 600; line-height: 20px; padding: 0 10px; border-radius: 999px; white-space: nowrap; }
    .badge-NEW_TRAVELER { background: #f3f4f6; color: #374151; }
    .badge-EXPLORER { background: #e0e7ff; color: #3730a3; }
    .badge-GLOBETROTTER { background: #fef3c7; color: #92400e; }
    .badge-TRUSTED_TRAVELER { background: #dcfce7; color: #166534; }
    @media (prefers-color-scheme: dark) {
      .badge-NEW_TRAVELER { background: #374151; color: #d1d5db; }
      .badge-EXPLORER { background: #312e81; color: #c7d2fe; }
      .badge-GLOBETROTTER { background: #78350f; color: #fde68a; }
      .badge-TRUSTED_TRAVELER { background: #14532d; color: #bbf7d0; }
    }
  `,
})
export class TravelerBadgeChip {
  readonly badge = input.required<TravelerBadge>();
  protected readonly text = computed(() => label(this.badge()));
}
