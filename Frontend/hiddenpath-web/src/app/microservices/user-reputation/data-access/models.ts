/** Types mirroring the DTOs of user-reputation-service. */

export type UserStatus = 'ACTIVE' | 'SUSPENDED' | 'BANNED';
export type TrustLevel = 'NEWCOMER' | 'BRONZE' | 'SILVER' | 'GOLD' | 'PLATINUM';
export type TravelerBadge = 'NEW_TRAVELER' | 'EXPLORER' | 'GLOBETROTTER' | 'TRUSTED_TRAVELER';
export type GuideBadge = 'TOP_RATED' | 'TEN_EXPERIENCES_COMPLETED';
export type ReportStatus = 'PENDING' | 'IN_REVIEW' | 'RESOLVED' | 'REJECTED';
export type ReportTargetType = 'USER' | 'REVIEW';

export interface User {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
  phone: string | null;
  country: string | null;
  avatarUrl: string | null;
  bio: string | null;
  status: UserStatus;
  trustLevel: TrustLevel;
  createdAt: string;
}

export interface UserCreateRequest {
  phone?: string | null;
  country?: string | null;
  avatarUrl?: string | null;
  bio?: string | null;
}

export interface UserUpdateRequest extends UserCreateRequest {
  firstName?: string | null;
  lastName?: string | null;
}

export interface Reputation {
  guideId: string;
  averageRating: number;
  totalReviews: number;
  distribution: Record<string, number>;
  /** Averages of the optional detailed ratings, null when nobody gave them. */
  details: { communication: number | null; safety: number | null; authenticity: number | null };
}

export interface GuideBadges {
  guideId: string;
  completedBookings: number;
  /** Badges the guide has right now. */
  badges: GuideBadge[];
}

export interface TravelerProfile {
  userId: string;
  completedBookings: number;
  cancelledBookings: number;
  reliabilityRate: number | null;
  citiesVisited: string[];
  reviewsWritten: number;
  reviewRate: number | null;
  badge: TravelerBadge;
}

export interface ReviewableExperience {
  bookingId: string;
  experienceId: string;
  title: string;
  city: string;
  guideId: string;
  bookingDate: string;
}

export interface Review {
  id: string;
  authorId: string;
  authorName: string;
  experienceId: string;
  guideId: string;
  rating: number;
  comment: string | null;
  createdAt: string;
  /** A report on it was confirmed: only its author and admins still get it (includeHidden). */
  hidden: boolean;
  /** Public answer of the guide. */
  guideReply: string | null;
  guideRepliedAt: string | null;
  communicationRating: number | null;
  safetyRating: number | null;
  authenticityRating: number | null;
}

export interface ReviewCreateRequest {
  experienceId: string;
  guideId: string;
  rating: number;
  comment?: string | null;
  communicationRating?: number | null;
  safetyRating?: number | null;
  authenticityRating?: number | null;
}

export interface Report {
  id: string;
  reporterId: string;
  targetType: ReportTargetType;
  targetId: string;
  reason: string;
  description: string | null;
  status: ReportStatus;
  adminNote: string | null;
  createdAt: string;
  resolvedAt: string | null;
}

export interface ReportCreateRequest {
  targetType: ReportTargetType;
  targetId: string;
  reason: string;
  description?: string | null;
}

export interface ReportUpdateRequest {
  status: ReportStatus;
  adminNote?: string | null;
}

export interface PageQuery {
  page?: number;
  size?: number;
  sort?: string;
}

export type GuideApplicationStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface GuideApplication {
  id: string;
  applicantId: string;
  applicantName: string;
  applicantEmail: string;
  city: string;
  languages: string;
  motivation: string;
  status: GuideApplicationStatus;
  adminNote: string | null;
  createdAt: string;
  decidedAt: string | null;
}

export interface GuideApplicationCreateRequest {
  city: string;
  languages: string;
  motivation: string;
}

export type AppealStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED';

export interface Appeal {
  id: string;
  userId: string;
  userName: string;
  userEmail: string;
  message: string;
  status: AppealStatus;
  adminNote: string | null;
  createdAt: string;
  decidedAt: string | null;
}

/** The guide's rating and trust level from recordedAt until the next point. */
export interface ReputationPoint {
  recordedAt: string;
  averageRating: number | null;
  totalReviews: number;
  trustLevel: TrustLevel;
}
