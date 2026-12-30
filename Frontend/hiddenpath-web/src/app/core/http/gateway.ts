import { environment } from '@env';

/** Base URL of one microservice behind the api-gateway, e.g. serviceUrl('user-reputation-service'). */
export function serviceUrl(serviceId: string): string {
  return `${environment.gatewayUrl}/${serviceId}/api`;
}

/** Spring Data page, as returned by the Java services (PageResponse). */
export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

/** Turns an object into HttpParams-friendly values, dropping null/undefined/empty strings. */
export function cleanParams<T extends object>(params: T): Record<string, string | number | boolean> {
  const out: Record<string, string | number | boolean> = {};
  for (const [k, v] of Object.entries(params)) {
    if (v !== null && v !== undefined && v !== '') {
      out[k] = v as string | number | boolean;
    }
  }
  return out;
}
