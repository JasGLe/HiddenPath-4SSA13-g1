/** Types mirroring the DTOs of experience-service. */

export type ExperienceStatus = 'DRAFT' | 'PENDING_REVIEW' | 'PUBLISHED' | 'REJECTED' | 'ARCHIVED';

export interface Experience {
  id: string;
  guideId: string;
  title: string;
  description: string;
  price: number;
  durationMinutes: number;
  maxParticipants: number;
  city: string;
  status: ExperienceStatus;
  categoryId: string;
  categoryName: string | null;
  coverImageUrl: string | null;
  images: ExperienceImage[];
  /** Last moderation refusal reason (REJECTED only). */
  rejectionReason?: string | null;
  /** Calendar connected by the guide (profile id in guide-service), null when none. */
  guideProfileId?: number | null;
}

/** Body of POST/PUT. No guideId: the backend takes it from the JWT (claim sub). */
export interface ExperienceRequest {
  title: string;
  description: string;
  price: number;
  durationMinutes: number;
  maxParticipants: number;
  city: string;
  categoryId: string;
}

export interface ExperienceFilter {
  categoryId?: string | null;
  status?: ExperienceStatus | '' | null;
  guideId?: string | null;
  city?: string | null;
  q?: string | null;
  minPrice?: number | null;
  maxPrice?: number | null;
}

export interface Category {
  id: string;
  name: string;
}

export interface PageQuery {
  page?: number;
  size?: number;
  sort?: string;
}
export interface ExperienceImage {
  id: string;
  url: string;
  cover: boolean;
  experienceId: string;
}

/** Body of POST/PUT images. url = data URL of the photo uploaded from the computer. */
export interface ExperienceImageRequest {
  url: string;
  cover: boolean;
}

export interface ExperienceSummary {
  id: string;
  guideId: string;
  title: string;
  city: string;
  status: ExperienceStatus;
}

/** GET /api/experiences/:id/guide-reputation (user-reputation-service). */
export interface GuideReputationView {
  experience: ExperienceSummary;
  reputation: { guideId: string; averageRating: number; totalReviews: number; distribution: Record<string, number> };
}

/** GET /api/experiences/:id/booking-readiness (guide-service + user-reputation-service). */
export interface BookingReadiness {
  experience: ExperienceSummary;
  guideAvailable: boolean;
  averageRating: number;
  totalReviews: number;
  bookable: boolean;
  reason: string;
}

/** GET /api/experiences/guide-profiles: profiles of guide-service to pick from a list. */
export interface GuideProfileOption {
  id: number;
  label: string;
}

export interface SubmissionResult {
  experienceId: string;
  status: ExperienceStatus;
  message: string;
}

/** notification-service (ASP.NET) */
export interface AppNotification {
  id: string;
  userId: string;
  type: string;
  title: string;
  message: string;
  isRead: boolean;
  createdAt: string;
  referenceId?: string | null;
  /** Moderation findings attached to a rejection (rule, severity, message, suggestion). */
  details?: NotificationDetail[] | null;
}

export interface NotificationDetail {
  rule: string;
  severity: string;
  field?: string | null;
  message: string;
  suggestion?: string | null;
}

export interface NotificationPage {
  items: AppNotification[];
  page: number;
  size: number;
  total: number;
  totalPages: number;
}