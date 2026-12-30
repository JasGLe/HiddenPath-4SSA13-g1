import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { PriceSuggestion, QualityScore, ValidationReport } from '../data-access/insights.models';
import { ExperienceSession } from '../data-access/session';
import { ExperienceInsightsPage } from './experience-insights.page';

const EXP = 'http://localhost:8888/experience-service/api/experiences';
const CORRELATION = '67aef27d-dcb0-4936-af9b-0381f50590b4';

const EXPERIENCE = {
  id: 'e1', guideId: 'g1', title: 'Kayak a Tabarka', description: 'd', price: 45, durationMinutes: 120, maxParticipants: 8,
  city: 'Tabarka', status: 'DRAFT', categoryId: 'c1', categoryName: 'Nature', coverImageUrl: null, images: [], rejectionReason: null,
};

const QUALITY: QualityScore = {
  experienceId: 'e1', score: 62, grade: 'C', degraded: true, tips: ['Add photos'],
  criteria: [
    { code: 'DESCRIPTION', label: 'Description', points: 10, max: 25, advice: 'Describe the route in more detail' },
    { code: 'PRICE', label: 'Price', points: 15, max: 15, advice: null },
  ],
};

const PRICE: PriceSuggestion = {
  experienceId: 'e1', available: true, scope: 'CITY', samples: 4, currentPrice: 45, suggestedPrice: 52, low: 40, high: 60,
  degraded: false, lines: [{ label: 'Median of comparable experiences', amount: 50 }], explanation: 'Median of 4 experiences in Tabarka.',
};

function report(accepted: boolean): ValidationReport {
  return {
    accepted, blockingCount: accepted ? 0 : 1, warningCount: 0, rulesEvaluated: 7, evaluatedAt: '2026-12-30T10:00:00Z',
    violations: accepted ? [] : [{ rule: 'IMAGE_REQUIRED', severity: 'BLOCKING', field: 'images', message: 'No photo', suggestion: 'Add at least one photo' }],
  };
}

describe('ExperienceInsightsPage', () => {
  let http: HttpTestingController;
  const session = { isAdmin: vi.fn() };

  beforeEach(() => {
    session.isAdmin.mockReset().mockReturnValue(false);
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: ExperienceSession, useValue: session }],
    });
    http = TestBed.inject(HttpTestingController);
  });

  /** Opens the page of a draft that was never reviewed (validation-report answers 404). */
  function create(price: PriceSuggestion = PRICE): ComponentFixture<ExperienceInsightsPage> {
    const fixture = TestBed.createComponent(ExperienceInsightsPage);
    fixture.componentRef.setInput('id', 'e1');
    fixture.detectChanges();
    http.expectOne(`${EXP}/e1`).flush(EXPERIENCE);
    http.expectOne(`${EXP}/e1/quality-score`).flush(QUALITY);
    http.expectOne(`${EXP}/e1/price-suggestion`).flush(price);
    http.expectOne(`${EXP}/e1/timeline`).flush([
      { from: null, to: 'DRAFT', actorId: 'g1', actor: 'guide1', reason: null, correlationId: null, at: '2026-12-30T09:00:00Z' },
      { from: 'DRAFT', to: 'PENDING_REVIEW', actorId: 'g1', actor: 'guide1', reason: null, correlationId: CORRELATION, at: '2026-12-30T09:05:00Z' },
    ]);
    http.expectOne(`${EXP}/e1/validation-report`).flush({ message: 'never reviewed' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    return fixture;
  }

  it('shows the score, the advice of each criterion and the degraded mention', () => {
    const el: HTMLElement = create().nativeElement;

    expect(el.querySelector('.in-ring')?.textContent).toContain('62');
    expect(el.querySelector('.in-ring')?.classList.contains('in-grade-C')).toBe(true);
    expect(el.textContent).toContain('Describe the route in more detail');
    expect(el.textContent).toContain('Guide reputation unavailable');
    const bars = Array.from(el.querySelectorAll<HTMLElement>('.in-bar span'));
    expect(bars.map((b) => b.style.width)).toEqual(['40%', '100%']);
    expect(bars[1].classList.contains('in-bar-full')).toBe(true);
  });

  it('shows the suggested price with its calculation and the status history', () => {
    const el: HTMLElement = create().nativeElement;

    expect(el.querySelector('.ex-price-big')?.textContent).toContain('52');
    expect(el.textContent).toContain('4 comparable');
    expect(el.textContent).toContain('Median of 4 experiences in Tabarka.');
    expect(el.querySelector('.in-timeline')?.textContent).toContain('Draft');
  });

  it('links each traced status change to the Operations console, for an administrator only', () => {
    expect(create().nativeElement.querySelector('.in-trace')).toBeNull();

    session.isAdmin.mockReturnValue(true);
    const link: HTMLAnchorElement = create().nativeElement.querySelector('.in-trace');
    expect(link.getAttribute('href')).toBe(`/admin/experiences/operations?correlation=${CORRELATION}`);
  });

  it('explains why there is no price suggestion when too few experiences are comparable', () => {
    const el: HTMLElement = create({
      ...PRICE, available: false, scope: null, samples: 1, suggestedPrice: null, low: null, high: null, lines: [],
      explanation: 'Not enough comparable experiences.',
    }).nativeElement;

    expect(el.querySelector('.ex-price-big')).toBeNull();
    expect(el.textContent).toContain('Not enough comparable experiences.');
  });

  it('invites to run the check when the experience was never reviewed, then shows the findings', () => {
    const fixture = create();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('No report yet');

    fixture.componentInstance.runPreview();
    fixture.detectChanges();
    const button = Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes('Checking'));
    expect(button?.disabled).toBe(true);
    http.expectOne({ method: 'POST', url: `${EXP}/e1/validate-preview` }).flush(report(false));
    fixture.detectChanges();

    expect(el.textContent).toContain('Would be rejected');
    expect(el.querySelector('.vl-blocking')?.textContent).toContain('Add at least one photo');
    expect(el.textContent).not.toContain('last review');
  });

  it('re-enables the check after a failure and says when every rule passes', () => {
    const fixture = create();
    const page = fixture.componentInstance;

    page.runPreview();
    http.expectOne({ method: 'POST', url: `${EXP}/e1/validate-preview` }).flush('down', { status: 503, statusText: 'Service Unavailable' });
    page.runPreview();
    http.expectOne({ method: 'POST', url: `${EXP}/e1/validate-preview` }).flush(report(true));
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Would be published');
    expect(fixture.nativeElement.textContent).toContain('Every rule passes.');
  });

  it('shows "not found" when the experience cannot be read', () => {
    const fixture = TestBed.createComponent(ExperienceInsightsPage);
    fixture.componentRef.setInput('id', 'e1');
    fixture.detectChanges();
    http.expectOne(`${EXP}/e1`).flush({ message: 'not found' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Experience not found');
    http.verify();
  });
});
