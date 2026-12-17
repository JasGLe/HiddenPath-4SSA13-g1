import { ChipTone } from '@shared/ui/status-chip';
import { ExperienceStatus } from './models';

export const STATUS_TONE: Record<ExperienceStatus, ChipTone> = {
  DRAFT: 'neutral',
  PENDING_REVIEW: 'warning',
  PUBLISHED: 'success',
  REJECTED: 'danger',
  ARCHIVED: 'info',
};

export const ALL_STATUSES: ExperienceStatus[] = ['DRAFT', 'PENDING_REVIEW', 'PUBLISHED', 'REJECTED', 'ARCHIVED'];