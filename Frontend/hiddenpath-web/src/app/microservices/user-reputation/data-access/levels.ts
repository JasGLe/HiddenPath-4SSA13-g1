import { ChipTone } from '@shared/ui/status-chip';
import { GuideBadge, ReportStatus, TravelerBadge, TrustLevel, UserStatus } from './models';

/** Same thresholds as TrustLevel.java (min reviews, min average, min published experiences). */
export const TRUST_LEVELS: { level: TrustLevel; minReviews: number; minAverage: number; minExperiences: number }[] = [
  { level: 'NEWCOMER', minReviews: 0, minAverage: 0, minExperiences: 0 },
  { level: 'BRONZE', minReviews: 3, minAverage: 3.0, minExperiences: 0 },
  { level: 'SILVER', minReviews: 10, minAverage: 3.5, minExperiences: 1 },
  { level: 'GOLD', minReviews: 25, minAverage: 4.0, minExperiences: 2 },
  { level: 'PLATINUM', minReviews: 50, minAverage: 4.5, minExperiences: 3 },
];

/** Same thresholds as TravelerBadge.java (completed, reliability, cities, review rate). */
export const TRAVELER_BADGES: { badge: TravelerBadge; minCompleted: number; minReliability: number; minCities: number; minReviewRate: number }[] = [
  { badge: 'NEW_TRAVELER', minCompleted: 0, minReliability: 0, minCities: 0, minReviewRate: 0 },
  { badge: 'EXPLORER', minCompleted: 1, minReliability: 0, minCities: 1, minReviewRate: 0 },
  { badge: 'GLOBETROTTER', minCompleted: 3, minReliability: 0.8, minCities: 3, minReviewRate: 0 },
  { badge: 'TRUSTED_TRAVELER', minCompleted: 5, minReliability: 0.9, minCities: 3, minReviewRate: 0.5 },
];

/** Same thresholds as GuideBadge.java. */
export const GUIDE_BADGES: { badge: GuideBadge; label: string; icon: string; minReviews: number; minAverage: number; minCompleted: number }[] = [
  { badge: 'TOP_RATED', label: 'Top rated', icon: 'star', minReviews: 10, minAverage: 4.5, minCompleted: 0 },
  { badge: 'TEN_EXPERIENCES_COMPLETED', label: '10 experiences completed', icon: 'hiking', minReviews: 0, minAverage: 0, minCompleted: 10 },
];

export interface Requirement {
  label: string;
  current: number;
  target: number;
  /** 0..100 */
  percent: number;
  met: boolean;
  format: 'count' | 'rating' | 'percent';
}

function req(label: string, current: number, target: number, format: Requirement['format']): Requirement {
  const percent = target <= 0 ? 100 : Math.min(100, Math.round((current / target) * 100));
  return { label, current, target, percent, met: current >= target, format };
}

export function nextTrustLevel(level: TrustLevel) {
  const i = TRUST_LEVELS.findIndex((l) => l.level === level);
  return i >= 0 && i < TRUST_LEVELS.length - 1 ? TRUST_LEVELS[i + 1] : null;
}

/**
 * What the guide still needs for the next level. The number of reviewed experiences still
 * PUBLISHED is only known by the backend, so it is shown as a target without a current value.
 */
export function trustLevelRequirements(level: TrustLevel, totalReviews: number, average: number): Requirement[] {
  const next = nextTrustLevel(level);
  if (!next) return [];
  return [
    req('Reviews', totalReviews, next.minReviews, 'count'),
    req('Average rating', Math.round(average * 10) / 10, next.minAverage, 'rating'),
  ];
}

export function guideBadgeRequirements(badge: GuideBadge, totalReviews: number, average: number, completed: number): Requirement[] {
  const b = GUIDE_BADGES.find((x) => x.badge === badge)!;
  const list: Requirement[] = [];
  if (b.minReviews > 0) list.push(req('Reviews', totalReviews, b.minReviews, 'count'));
  if (b.minAverage > 0) list.push(req('Average rating', average, b.minAverage, 'rating'));
  if (b.minCompleted > 0) list.push(req('Completed bookings', completed, b.minCompleted, 'count'));
  return list;
}

export function nextTravelerBadge(badge: TravelerBadge) {
  const i = TRAVELER_BADGES.findIndex((b) => b.badge === badge);
  return i >= 0 && i < TRAVELER_BADGES.length - 1 ? TRAVELER_BADGES[i + 1] : null;
}

export function travelerBadgeRequirements(p: {
  badge: TravelerBadge; completedBookings: number; reliabilityRate: number | null; citiesVisited: string[]; reviewRate: number | null;
}): Requirement[] {
  const next = nextTravelerBadge(p.badge);
  if (!next) return [];
  const list = [
    req('Completed bookings', p.completedBookings, next.minCompleted, 'count'),
    req('Cities visited', p.citiesVisited.length, next.minCities, 'count'),
  ];
  if (next.minReliability > 0) list.push(req('Reliability', p.reliabilityRate ?? 0, next.minReliability, 'percent'));
  if (next.minReviewRate > 0) list.push(req('Review rate', p.reviewRate ?? 0, next.minReviewRate, 'percent'));
  return list;
}

export function label(value: string): string {
  return value.charAt(0) + value.slice(1).toLowerCase().replace(/_/g, ' ');
}

export function userStatusTone(s: UserStatus): ChipTone {
  return s === 'ACTIVE' ? 'success' : s === 'SUSPENDED' ? 'warning' : 'danger';
}

export function reportStatusTone(s: ReportStatus): ChipTone {
  return ({ PENDING: 'warning', IN_REVIEW: 'info', RESOLVED: 'success', REJECTED: 'neutral' } as const)[s];
}

export const REPORT_REASONS = ['Spam or advertising', 'Offensive language', 'Fake review', 'Fraud', 'Other'];

export function applicationStatusTone(s: 'PENDING' | 'APPROVED' | 'ACCEPTED' | 'REJECTED'): ChipTone {
  return s === 'PENDING' ? 'warning' : s === 'REJECTED' ? 'neutral' : 'success';
}
