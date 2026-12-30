import { ExperienceStatus } from './models';

/** Types of the moderation, insights, audit and operations endpoints of experience-service. */

export type Severity = 'BLOCKING' | 'WARNING';

/** One finding of the moderation rules: what is wrong and how to fix it. */
export interface RuleViolation {
  rule: string;
  severity: Severity;
  field: string | null;
  message: string;
  suggestion: string | null;
}

/** POST /:id/validate-preview and GET /:id/validation-report. */
export interface ValidationReport {
  accepted: boolean;
  blockingCount: number;
  warningCount: number;
  rulesEvaluated: number;
  violations: RuleViolation[];
  evaluatedAt: string;
}

export interface QualityCriterion {
  code: string;
  label: string;
  points: number;
  max: number;
  advice: string | null;
}

/** GET /:id/quality-score (user-reputation-service is called for the guide reputation). */
export interface QualityScore {
  experienceId: string;
  score: number;
  grade: 'A' | 'B' | 'C' | 'D';
  /** true when the guide reputation could not be read: a neutral value was used. */
  degraded: boolean;
  criteria: QualityCriterion[];
  tips: string[];
}

export interface PriceLine {
  label: string;
  amount: number;
}

/** GET /:id/price-suggestion. */
export interface PriceSuggestion {
  experienceId: string;
  /** false when there are not enough comparable published experiences. */
  available: boolean;
  scope: 'CITY' | 'CATEGORY' | null;
  samples: number;
  currentPrice: number;
  suggestedPrice: number | null;
  low: number | null;
  high: number | null;
  degraded: boolean;
  lines: PriceLine[];
  explanation: string;
}

/** GET /:id/timeline: one status change. */
export interface TimelineEntry {
  from: ExperienceStatus | null;
  to: ExperienceStatus;
  actorId: string | null;
  actor: string | null;
  reason: string | null;
  correlationId: string | null;
  at: string;
}

/** GET /:id/overview: experience + guide reputation + guide profile, called in parallel. */
export interface ExperienceOverview {
  experience: { id: string; guideId: string; title: string; city: string; price: number; status: ExperienceStatus };
  guideReputation: { available: boolean; averageRating: number | null; totalReviews: number | null; message: string | null };
  guide: { requested: boolean; available: boolean; availableOnSlot: boolean | null; message: string | null };
  activity: { averageRating: number | null; reviewCount: number; confirmedBookings: number; completedBookings: number };
  /** true when at least one remote service did not answer. */
  degraded: boolean;
  unavailableServices: string[];
  elapsedMs: number;
}

// ---- administrator: operations ----

/** GET /outbox/stats: events waiting to be sent to RabbitMQ. */
export interface OutboxStats {
  pending: number;
  sent: number;
  failed: number;
  oldestPendingAt: string | null;
  oldestPendingAgeSeconds: number;
}

export interface TraceStep {
  at: string;
  step: string;
  detail: string;
  actor: string | null;
}

/** GET /trace/:correlationId: every step of one request across HTTP, outbox and RabbitMQ. */
export interface Trace {
  correlationId: string;
  stepCount: number;
  durationMs: number;
  steps: TraceStep[];
}

export interface BreakerSnapshot {
  service: string;
  state: string;
  failureRate: number;
  bufferedCalls: number;
  failedCalls: number;
  notPermittedCalls: number;
}

export type ChaosMode = 'LATENCY' | 'FAILURE';

export interface ChaosFault {
  service: string;
  mode: ChaosMode;
  latencyMs: number;
  until: string;
}

export interface ChaosRequest {
  service: string;
  mode: ChaosMode;
  latencyMs?: number;
  durationSeconds?: number;
}

/** GET /resilience/state. */
export interface ResilienceState {
  chaosEnabled: boolean;
  circuitBreakers: BreakerSnapshot[];
  activeFaults: ChaosFault[];
  /** Running instances of each called service (Eureka); 0 = stopped. */
  availableInstances?: Record<string, number>;
}

/** Services a simulated failure can target (ChaosService.SERVICES). */
export const CHAOS_SERVICES = ['user-reputation-service', 'guide-service'] as const;

// ---- notification-service ----

export type NotificationLanguage = 'fr' | 'en';

/** GET/PUT /notifications/preferences. */
export interface NotificationPreferences {
  language: NotificationLanguage | null;
  mutedTypes: string[];
  mutableTypes: string[];
  alwaysDeliveredTypes: string[];
  updatedAt: string | null;
}

export interface NotificationTypeCount {
  type: string;
  total: number;
  unread: number;
}

/** GET /notifications/admin/stats. */
export interface NotificationStats {
  total: number;
  unread: number;
  byType: NotificationTypeCount[];
  replica: {
    instance: string | null;
    liveConnections: number;
    pushedLive: number;
    consumers: { name: string; connected: boolean }[];
  };
}
