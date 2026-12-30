export interface Guide {
  id: number;
  userId: number;
  profil: string;
}

export interface GuideRequest {
  userId: number;
  profil: string;
}

export type SlotStatus = 'AVAILABLE' | 'BLOCKED';

export interface AvailabilitySlotRequest {
  startDateTime: string;
  endDateTime: string;
  status: SlotStatus;
}

export interface AvailabilitySlot {
  id: number;
  startDateTime: string;
  endDateTime: string;
  status: SlotStatus;
}

export interface AvailabilityCheckResponse {
  available: boolean;
}

export interface UnavailabilityPeriodRequest {
  startDateTime: string;
  endDateTime: string;
}

export interface UnavailabilityPeriod {
  id: number;
  startDateTime: string;
  endDateTime: string;
}
