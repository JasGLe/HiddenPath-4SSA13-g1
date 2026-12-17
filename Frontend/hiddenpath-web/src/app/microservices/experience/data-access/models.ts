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
  images: unknown[];
}

export interface ExperienceRequest {
  guideId: string;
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

export interface ExperienceImageRequest {
  url: string;
  cover: boolean;
}
