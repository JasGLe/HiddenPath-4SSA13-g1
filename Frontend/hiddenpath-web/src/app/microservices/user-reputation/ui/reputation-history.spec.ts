import { TestBed } from '@angular/core/testing';
import { ReputationPoint } from '../data-access/models';
import { ReputationHistory } from './reputation-history';

describe('ReputationHistory', () => {
  const ago = (days: number) => new Date(Date.now() - days * 86_400_000).toISOString();
  const point = (days: number, averageRating: number | null, trustLevel: ReputationPoint['trustLevel']): ReputationPoint =>
    ({ recordedAt: ago(days), averageRating, totalReviews: 3, trustLevel });

  function render(points: ReputationPoint[]): HTMLElement {
    const f = TestBed.createComponent(ReputationHistory);
    f.componentRef.setInput('points', points);
    f.detectChanges();
    return f.nativeElement;
  }

  it('draws steps, leaves a gap without reviews, and merges equal levels', () => {
    const el = render([point(100, 5, 'NEWCOMER'), point(75, 3, 'BRONZE'), point(50, null, 'NEWCOMER'), point(25, 4, 'NEWCOMER')]);
    expect(el.querySelector('path')!.getAttribute('d')).toBe('M0 0H25L25 50H50M75 25H100');
    expect([...el.querySelectorAll('.lv')].map((l) => l.textContent)).toEqual(['Newcomer', 'Bronze', 'Newcomer']);
    expect(el.querySelector('.read')!.textContent).toContain('4.0');
    expect(el.querySelectorAll('tbody tr').length).toBe(4);
  });

  it('works with one point just recorded, and with none', () => {
    expect(render([point(0, 5, 'NEWCOMER')]).querySelector('path')!.getAttribute('d')).toContain('H100');
    expect(render([]).textContent).toContain('Nothing recorded yet');
  });
});
