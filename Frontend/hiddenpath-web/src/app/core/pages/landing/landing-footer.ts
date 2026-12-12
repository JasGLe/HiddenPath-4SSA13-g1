import { Component, ChangeDetectionStrategy, inject } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '@core/auth/auth.service';

@Component({
  selector: 'app-landing-footer',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatIconModule],
  template: `
    <footer class="ft">
      <div class="ft-inner">
        <div class="ft-brand">
          <span class="logo"><mat-icon>explore</mat-icon></span>
          <span class="name">HiddenPath</span>
          <p class="tagline">Discover hidden experiences with local guides.</p>
        </div>
        <div class="ft-col">
          <h4>Product</h4>
          <button class="ft-link" (click)="scrollTo('features')">Features</button>
          <button class="ft-link" (click)="scrollTo('how-it-works')">How it works</button>
          <button class="ft-link" (click)="scrollTo('actors')">Travelers &amp; guides</button>
        </div>
        <div class="ft-col">
          <h4>Account</h4>
          <button class="ft-link" (click)="auth.login('/')">Log in</button>
          <button class="ft-link" (click)="auth.register('/app/account')">Create account</button>
        </div>
        <div class="ft-col">
          <h4>Project</h4>
          <p class="stack">Distributed web &amp; microservices course project.</p>
          <p class="stack">Spring Boot, Spring Cloud Gateway, Eureka, Keycloak, RabbitMQ, .NET, Angular</p>
        </div>
      </div>
      <div class="ft-bottom">
        <span>&copy; {{ year }} HiddenPath</span>
      </div>
    </footer>
  `,
  styles: `
    .ft {
      background: var(--lp-ink, #101828); color: #cfd4dc; padding: 56px 24px 0;
    }
    .ft-inner {
      max-width: 1200px; margin: 0 auto;
      display: grid; grid-template-columns: 2fr 1fr 1fr 1.5fr; gap: 40px;
    }
    .ft-brand { display: flex; flex-direction: column; gap: 8px; }
    .logo {
      width: 32px; height: 32px; border-radius: 10px; display: grid; place-items: center; color: #fff;
      background: linear-gradient(135deg, #2f6bff, #7a4cf0);
    }
    .logo mat-icon { font-size: 20px; width: 20px; height: 20px; }
    .name { font-weight: 700; font-size: 17px; color: #fff; }
    .tagline { font-size: 13px; margin: 0; color: #98a2b3; }
    .ft-col { display: flex; flex-direction: column; gap: 8px; }
    h4 { margin: 0 0 4px; font-size: 13px; font-weight: 600; text-transform: uppercase; letter-spacing: .06em; color: #98a2b3; }
    a { text-decoration: none; color: #cfd4dc; font-size: 14px; transition: color .15s; }
    a:hover { color: #fff; }
    .ft-link {
      border: none; background: none; cursor: pointer; font-family: inherit;
      text-decoration: none; color: #cfd4dc; font-size: 14px; transition: color .15s;
      padding: 0; text-align: left;
    }
    .ft-link:hover { color: #fff; }
    .stack { margin: 0; font-size: 13px; color: #98a2b3; line-height: 1.5; }
    .ft-bottom {
      max-width: 1200px; margin: 40px auto 0; padding: 20px 0;
      border-top: 1px solid rgba(255,255,255,.1); font-size: 13px; color: #667085;
    }
    @media (max-width: 960px) {
      .ft-inner { grid-template-columns: 1fr 1fr; }
    }
    @media (max-width: 600px) {
      .ft { padding: 40px 16px 0; }
      .ft-inner { grid-template-columns: 1fr; gap: 28px; }
    }
  `,
})
export class LandingFooter {
  protected readonly auth = inject(AuthService);
  protected readonly year = new Date().getFullYear();

  protected scrollTo(id: string): void {
    const behavior = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ? 'instant' as const : 'smooth' as const;
    document.getElementById(id)?.scrollIntoView({ behavior });
  }
}
