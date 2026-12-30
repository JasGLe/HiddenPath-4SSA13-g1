import { Component, computed, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { GUIDE_BADGES, label } from '../data-access/levels';
import { GuideBadge, TravelerBadge, TrustLevel } from '../data-access/models';

const BADGE_STYLES = `
  .badge { display: inline-flex; align-items: center; gap: 6px; font-size: 12px; font-weight: 600; line-height: 22px;
    padding: 0 10px 0 8px; border-radius: 999px; white-space: nowrap; border: 1px solid transparent; }
  .badge::before { content: ''; width: 7px; height: 7px; border-radius: 50%; background: currentColor; opacity: .85; }
`;

/** Guide trust level chip with a distinct colour per level. Exported for other services. */
@Component({
  selector: 'app-trust-level-badge',
  template: `<span [class]="'badge level-' + level()">{{ text() }}</span>`,
  styles: BADGE_STYLES + `
    .level-NEWCOMER { background: #f2f4f7; color: #475467; border-color: #e4e7ec; }
    .level-BRONZE { background: #fff4e5; color: #b54708; border-color: #fedcb2; }
    .level-SILVER { background: #eef2f8; color: #3e4c63; border-color: #d5dde9; }
    .level-GOLD { background: #fff8db; color: #a15c07; border-color: #fbe38e; }
    .level-PLATINUM { background: #ecf5ff; color: #175cd3; border-color: #c4dcff; }
  `,
})
export class TrustLevelBadge {
  readonly level = input.required<TrustLevel>();
  protected readonly text = computed(() => label(this.level()));
}

@Component({
  selector: 'app-traveler-badge',
  template: `<span [class]="'badge badge-' + badge()">{{ text() }}</span>`,
  styles: BADGE_STYLES + `
    .badge-NEW_TRAVELER { background: #f2f4f7; color: #475467; border-color: #e4e7ec; }
    .badge-EXPLORER { background: #e8efff; color: #2f5bdb; border-color: #c8d6ff; }
    .badge-GLOBETROTTER { background: #f0eaff; color: #6a3fd6; border-color: #dccdff; }
    .badge-TRUSTED_TRAVELER { background: #e3f7ea; color: #0b7a3b; border-color: #b6e8c8; }
  `,
})
export class TravelerBadgeChip {
  readonly badge = input.required<TravelerBadge>();
  protected readonly text = computed(() => label(this.badge()));
}

/** One badge earned by a guide. */
@Component({
  selector: 'app-guide-badge',
  imports: [MatIconModule],
  template: `<span [class]="'gb gb-' + badge()"><mat-icon aria-hidden="true">{{ info().icon }}</mat-icon>{{ info().label }}</span>`,
  styles: `
    .gb { display: inline-flex; align-items: center; gap: 4px; font-size: 12px; font-weight: 600; line-height: 22px;
      padding: 0 10px 0 6px; border-radius: 999px; white-space: nowrap; border: 1px solid transparent; }
    .gb mat-icon { font-size: 15px; width: 15px; height: 15px; }
    .gb-TOP_RATED { background: #fff8db; color: #a15c07; border-color: #fbe38e; }
    .gb-TEN_EXPERIENCES_COMPLETED { background: #e3f7ea; color: #0b7a3b; border-color: #b6e8c8; }
  `,
})
export class GuideBadgeChip {
  readonly badge = input.required<GuideBadge>();
  protected readonly info = computed(() => GUIDE_BADGES.find((b) => b.badge === this.badge())!);
}

/** Colours shared by charts and heroes. */
export const TRUST_LEVEL_COLORS: Record<TrustLevel, string> = {
  NEWCOMER: '#98a2b3', BRONZE: '#e0822c', SILVER: '#7d8ba1', GOLD: '#eab308', PLATINUM: '#2f6bff',
};
export const TRAVELER_BADGE_COLORS: Record<TravelerBadge, string> = {
  NEW_TRAVELER: '#98a2b3', EXPLORER: '#2f6bff', GLOBETROTTER: '#7a4cf0', TRUSTED_TRAVELER: '#12a150',
};
