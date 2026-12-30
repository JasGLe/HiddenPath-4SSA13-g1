import { Component, ChangeDetectionStrategy } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RevealOnScrollDirective } from './reveal-on-scroll.directive';

@Component({
  selector: 'app-how-it-works',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatIconModule, RevealOnScrollDirective],
  template: `
    <section class="how" id="how-it-works" aria-labelledby="how-title">
      <div class="how-inner" appReveal>
        <h2 id="how-title" class="section-title">How it works</h2>
        <p class="section-sub">From discovery to review in four simple steps.</p>
        <div class="steps">
          <div class="line" aria-hidden="true">
            <svg viewBox="0 0 4 320" preserveAspectRatio="none" class="line-svg">
              <line x1="2" y1="0" x2="2" y2="320" stroke="#2f6bff" stroke-width="2" stroke-dasharray="6 4"
                    class="draw-v"/>
            </svg>
          </div>
          @for (s of steps; track s.num; let i = $index) {
            <div class="step">
              <div class="num" [style.background]="s.bg" [style.color]="s.color">{{ s.num }}</div>
              <div class="step-body">
                <h3>{{ s.title }}</h3>
                <p>{{ s.desc }}</p>
              </div>
            </div>
          }
        </div>
      </div>
    </section>
  `,
  styles: `
    .how { padding: 80px 24px; background: #fff; }
    .how-inner { max-width: 720px; margin: 0 auto; text-align: center; }
    .section-title {
      font-size: 32px; font-weight: 800; letter-spacing: -0.02em;
      color: var(--lp-ink, #101828); margin: 0 0 8px;
    }
    .section-sub { font-size: 16px; color: var(--lp-muted, #667085); margin: 0 0 48px; }
    .steps { position: relative; display: flex; flex-direction: column; gap: 36px; text-align: left; padding-left: 56px; }
    .line {
      position: absolute; left: 22px; top: 24px; bottom: 24px; width: 4px;
    }
    .line-svg { width: 4px; height: 100%; }
    .draw-v {
      stroke-dashoffset: 320;
    }
    .lp-revealed .draw-v {
      animation: lpDrawV 1.5s ease-out forwards 0.3s;
    }
    @keyframes lpDrawV { to { stroke-dashoffset: 0; } }
    .step { display: flex; align-items: flex-start; gap: 20px; position: relative; }
    .num {
      position: absolute; left: -56px; width: 44px; height: 44px; border-radius: 50%;
      display: grid; place-items: center; font-weight: 800; font-size: 18px; flex-shrink: 0;
    }
    h3 { margin: 0 0 4px; font-size: 17px; font-weight: 700; color: var(--lp-ink, #101828); }
    p { margin: 0; font-size: 14px; line-height: 1.6; color: var(--lp-muted, #667085); }
    @media (max-width: 600px) {
      .how { padding: 56px 16px; }
      .section-title { font-size: 26px; }
    }
    @media (prefers-reduced-motion: reduce) {
      .draw-v { animation: none !important; stroke-dashoffset: 0; }
    }
  `,
})
export class HowItWorks {
  protected readonly steps = [
    { num: 1, title: 'Discover', desc: 'Browse experiences by category and location. Find hidden gems you won\'t see in travel guides.', bg: 'var(--lp-blue-soft)', color: 'var(--lp-blue)' },
    { num: 2, title: 'Book', desc: 'Pick a time slot, confirm your spot, and get a booking confirmation in seconds.', bg: 'var(--lp-green-soft)', color: 'var(--lp-green)' },
    { num: 3, title: 'Experience', desc: 'Meet your local guide and enjoy an authentic, insider-led adventure.', bg: 'var(--lp-violet-soft)', color: 'var(--lp-violet)' },
    { num: 4, title: 'Review', desc: 'Rate your experience, help guides build their reputation, and inspire other travelers.', bg: 'var(--lp-orange-soft)', color: 'var(--lp-orange)' },
  ];
}
