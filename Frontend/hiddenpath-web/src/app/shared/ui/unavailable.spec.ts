import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Unavailable } from './unavailable';

describe('Unavailable', () => {
  const err = (status: number, reason?: string) => new HttpErrorResponse({ status, error: { reason } });

  function render(error: unknown, needs?: string) {
    const f = TestBed.createComponent(Unavailable);
    f.componentRef.setInput('title', 'Users unavailable');
    f.componentRef.setInput('service', 'reputation');
    f.componentRef.setInput('needs', needs);
    f.componentRef.setInput('error', error);
    f.detectChanges();
    return { f, text: f.nativeElement.textContent as string };
  }

  it('names the service that is missing', () => {
    expect(render(err(503, 'Aucune instance disponible dans Eureka')).text).toContain('The reputation service cannot be reached');
    expect(render(err(503, 'Réponse en erreur du service'), 'booking').text).toContain('The booking service cannot be reached');
    expect(render(err(503, 'Aucune instance disponible dans Eureka'), 'booking').text).toContain('The reputation service cannot be reached');
    expect(render(err(0)).text).toContain('Check your connection');
    expect(render(err(500)).text).not.toContain('cannot be reached');
  });

  it('tries again by itself only while the gateway pauses the service', () => {
    vi.useFakeTimers();
    try {
      const count = (error: unknown, needs?: string) => {
        const { f } = render(error, needs);
        let n = 0;
        f.componentInstance.retry.subscribe(() => n++);
        vi.advanceTimersByTime(6000);
        return n;
      };
      expect(count(err(503, 'Circuit ouvert : ...'))).toBe(1);
      expect(count(err(503, 'Circuit ouvert : ...'), 'booking')).toBe(0);
      expect(count(err(503, 'Aucune instance disponible dans Eureka'))).toBe(0);
    } finally { vi.useRealTimers(); }
  });
});
