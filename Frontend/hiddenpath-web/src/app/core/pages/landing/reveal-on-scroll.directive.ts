import { Directive, ElementRef, inject, AfterViewInit, DestroyRef } from '@angular/core';

@Directive({ selector: '[appReveal]' })
export class RevealOnScrollDirective implements AfterViewInit {
  private readonly el = inject(ElementRef);
  private readonly destroy = inject(DestroyRef);

  ngAfterViewInit(): void {
    if (typeof window === 'undefined' || !('IntersectionObserver' in window)) {
      this.el.nativeElement.classList.add('lp-revealed');
      return;
    }
    const obs = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) {
          this.el.nativeElement.classList.add('lp-revealed');
          obs.disconnect();
        }
      },
      { threshold: 0.15 },
    );
    obs.observe(this.el.nativeElement);
    this.destroy.onDestroy(() => obs.disconnect());
  }
}
