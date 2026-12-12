import { Component, ChangeDetectionStrategy, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '@core/auth/auth.service';

@Component({
  selector: 'app-hero',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, MatIconModule],
  template: `
    <section class="hero" aria-labelledby="hero-title">
      <div class="hero-inner">
        <div class="hero-text">
          <h1 id="hero-title">Discover hidden experiences with local guides</h1>
          <p class="sub">Book unique activities led by passionate locals. Explore neighborhoods, food spots, and secret trails only insiders know.</p>
          <div class="hero-cta">
            <button mat-flat-button class="btn-primary" (click)="auth.register('/app/account')">
              <mat-icon>arrow_forward</mat-icon> Start exploring
            </button>
            <button mat-stroked-button (click)="auth.register('/app/account')">
              I'm a local guide
            </button>
          </div>
          <p class="note">Want to become a guide? Create a free account, then apply from your profile. Guides are approved by an admin.</p>
        </div>
        <div class="hero-visual" aria-hidden="true">
          <div class="card-float review lp-float">
            <div class="card-icon"><mat-icon>star</mat-icon></div>
            <div>
              <strong>4.8</strong>
              <span class="card-label">Excellent review</span>
            </div>
          </div>
          <div class="card-float booking lp-float">
            <div class="card-icon booking-icon"><mat-icon>check_circle</mat-icon></div>
            <div>
              <strong>Booking confirmed</strong>
              <span class="card-label">Tomorrow at 10 AM</span>
            </div>
          </div>
          <svg class="path-svg" viewBox="0 0 200 260" fill="none" xmlns="http://www.w3.org/2000/svg">
            <circle cx="40" cy="30" r="8" fill="#2f6bff" opacity="0.8"/>
            <circle cx="160" cy="130" r="6" fill="#7a4cf0" opacity="0.7"/>
            <circle cx="80" cy="230" r="7" fill="#ea5a0c" opacity="0.7"/>
            <path class="draw-line" d="M40 38 C60 80, 140 90, 160 124" stroke="#2f6bff" stroke-width="2" stroke-dasharray="4 4" fill="none"/>
            <path class="draw-line" d="M160 136 C140 170, 100 190, 80 223" stroke="#7a4cf0" stroke-width="2" stroke-dasharray="4 4" fill="none"/>
          </svg>
        </div>
      </div>
    </section>
  `,
  styles: `
    .hero {
      background: var(--lp-hero, linear-gradient(120deg,#eef4ff,#f4f0ff 48%,#fff4ea));
      padding: 120px 24px 80px; position: relative; overflow: hidden;
    }
    .hero-inner {
      max-width: 1200px; margin: 0 auto; display: flex; align-items: center; gap: 60px;
    }
    .hero-text { flex: 1 1 55%; min-width: 0; }
    h1 {
      margin: 0 0 16px; font-size: 48px; font-weight: 800; line-height: 1.12;
      letter-spacing: -0.03em; color: var(--lp-ink, #101828);
    }
    .sub {
      font-size: 18px; line-height: 1.6; color: var(--lp-muted, #667085);
      max-width: 520px; margin: 0 0 28px;
    }
    .hero-cta { display: flex; gap: 12px; flex-wrap: wrap; }
    .btn-primary { font-weight: 600; }
    .note {
      margin-top: 16px; font-size: 13px; color: var(--lp-muted, #667085);
      max-width: 420px;
    }
    .hero-visual {
      flex: 0 0 340px; height: 320px; position: relative;
    }
    .card-float {
      position: absolute; display: flex; align-items: center; gap: 12px;
      background: #fff; border-radius: 14px; padding: 14px 18px;
      box-shadow: 0 4px 20px rgba(16,24,40,.10); z-index: 1;
    }
    .card-icon {
      width: 40px; height: 40px; border-radius: 10px; display: grid; place-items: center;
      background: #fff4dc; color: #e08a00;
    }
    .card-icon mat-icon { font-size: 22px; width: 22px; height: 22px; }
    .booking-icon { background: #e3f7ea; color: #12a150; }
    .card-label { display: block; font-size: 12px; color: var(--lp-muted, #667085); }
    .review { top: 20px; right: 10px; animation: lpFloat 4s ease-in-out infinite; }
    .booking { bottom: 40px; left: 0; animation: lpFloat 4s ease-in-out infinite 1s; }
    .lp-float { animation-name: lpFloat; }
    @keyframes lpFloat {
      0%, 100% { transform: translateY(0); }
      50% { transform: translateY(-10px); }
    }
    .path-svg {
      position: absolute; top: 10px; left: 50px; width: 200px; height: 260px; opacity: .5;
    }
    .draw-line {
      stroke-dasharray: 200; stroke-dashoffset: 200;
      animation: lpDraw 2s ease-out forwards 0.5s;
    }
    @keyframes lpDraw { to { stroke-dashoffset: 0; } }

    @media (max-width: 960px) {
      .hero-inner { flex-direction: column; text-align: center; }
      .hero-text { flex: 1 1 auto; }
      .sub, .note { margin-left: auto; margin-right: auto; }
      .hero-cta { justify-content: center; }
      .hero-visual { flex: 0 0 220px; height: 220px; }
      h1 { font-size: 36px; }
    }
    @media (max-width: 600px) {
      .hero { padding: 100px 16px 56px; }
      h1 { font-size: 28px; }
      .sub { font-size: 16px; }
      .hero-visual { flex: 0 0 180px; height: 180px; }
      .card-float { padding: 10px 14px; font-size: 13px; }
    }
    @media (prefers-reduced-motion: reduce) {
      .lp-float, .review, .booking { animation: none !important; }
      .draw-line { animation: none !important; stroke-dashoffset: 0; }
    }
  `,
})
export class Hero {
  protected readonly auth = inject(AuthService);
}
