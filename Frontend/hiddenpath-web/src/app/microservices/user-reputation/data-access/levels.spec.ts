import { guideBadgeRequirements, nextTrustLevel, travelerBadgeRequirements, trustLevelRequirements } from './levels';

describe('reputation levels', () => {
  it('gives the next trust level and what is missing', () => {
    expect(nextTrustLevel('SILVER')?.level).toBe('GOLD');
    expect(nextTrustLevel('PLATINUM')).toBeNull();
    const reqs = trustLevelRequirements('SILVER', 14, 4.3);
    expect(reqs).toEqual([
      expect.objectContaining({ label: 'Reviews', current: 14, target: 25, met: false, percent: 56 }),
      expect.objectContaining({ label: 'Average rating', current: 4.3, target: 4.0, met: true, percent: 100 }),
    ]);
    expect(trustLevelRequirements('PLATINUM', 80, 4.9)).toEqual([]);
  });

  it('lists only the requirements a guide badge has', () => {
    expect(guideBadgeRequirements('TOP_RATED', 5, 4.8, 3)).toEqual([
      expect.objectContaining({ label: 'Reviews', current: 5, target: 10, percent: 50, met: false }),
      expect.objectContaining({ label: 'Average rating', target: 4.5, met: true }),
    ]);
    expect(guideBadgeRequirements('TEN_EXPERIENCES_COMPLETED', 0, 0, 12)).toEqual([
      expect.objectContaining({ label: 'Completed bookings', current: 12, target: 10, met: true, percent: 100 }),
    ]);
  });

  it('lists traveler badge requirements, rates included only when the next badge needs them', () => {
    const toGlobetrotter = travelerBadgeRequirements({ badge: 'EXPLORER', completedBookings: 2, reliabilityRate: 1, citiesVisited: ['Tunis'], reviewRate: 0 });
    expect(toGlobetrotter.map((r) => r.label)).toEqual(['Completed bookings', 'Cities visited', 'Reliability']);
    const toTrusted = travelerBadgeRequirements({ badge: 'GLOBETROTTER', completedBookings: 4, reliabilityRate: null, citiesVisited: ['a', 'b', 'c'], reviewRate: 0.25 });
    expect(toTrusted.find((r) => r.label === 'Review rate')).toEqual(expect.objectContaining({ current: 0.25, target: 0.5, percent: 50, met: false }));
    expect(toTrusted.find((r) => r.label === 'Reliability')?.current).toBe(0);
  });
});
