import { ChipTone } from '@shared/ui/status-chip';
import { ExperienceStatus } from './models';

export const STATUS_TONE: Record<ExperienceStatus, ChipTone> = {
  DRAFT: 'neutral',
  PENDING_REVIEW: 'warning',
  PUBLISHED: 'success',
  REJECTED: 'danger',
  ARCHIVED: 'info',
};

/** Readable label of each status, used by every badge of the experience pages. */
export const STATUS_LABEL: Record<ExperienceStatus, string> = {
  DRAFT: 'Draft',
  PENDING_REVIEW: 'Pending review',
  PUBLISHED: 'Published',
  REJECTED: 'Rejected',
  ARCHIVED: 'Archived',
};

export const ALL_STATUSES: ExperienceStatus[] = ['DRAFT', 'PENDING_REVIEW', 'PUBLISHED', 'REJECTED', 'ARCHIVED'];
