import { Component, ChangeDetectionStrategy, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '@core/auth/auth.service';
import { RevealOnScrollDirective } from './reveal-on-scroll.directive';

@Component({
  selector: 'app-cta-band',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, MatIconModule, RevealOnScrollDirective],
  template: `
    <section class="cta" aria-labelledby="cta-title" appReveal>
      <div class="cta-inner">
        <h2 id="cta-title">Ready to explore?</h2>
        <p>Join HiddenPath and discover experiences you won't find anywhere else.</p>
        <div class="cta-actions">
          <button mat-flat-button (click)="auth.register('/app/account')">
            <mat-icon>arrow_forward</mat-icon> Create a free account
          </button>
          <button mat-stroked-button (click)="auth.login('/')">Log in</button>
        </div>
      </div>
    </section>
  `,
  styles: `
    .cta {
      padding: 72px 24px;
      background: var(--lp-hero, linear-gradient(120deg,#eef4ff,#f4f0ff 48%,#fff4ea));
      text-align: center;
    }
    .cta-inner { max-width: 640px; margin: 0 auto; }
    h2 {
      font-size: 32px; font-weight: 800; letter-spacing: -0.02em;
      color: var(--lp-ink, #101828); margin: 0 0 8px;
    }
    p { font-size: 16px; color: var(--lp-muted, #667085); margin: 0 0 28px; }
    .cta-actions { display: flex; gap: 12px; justify-content: center; flex-wrap: wrap; }
    @media (max-width: 600px) {
      .cta { padding: 56px 16px; }
      h2 { font-size: 26px; }
    }
  `,
})
export class CtaBand {
  protected readonly auth = inject(AuthService);
}
