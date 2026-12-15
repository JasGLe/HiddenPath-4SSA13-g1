import { Component, ChangeDetectionStrategy, inject, signal, DestroyRef, OnInit } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { AuthService } from '@core/auth/auth.service';

@Component({
  selector: 'app-landing-header',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, MatButtonModule, MatIconModule, MatMenuModule],
  template: `
    <header class="hdr" [class.scrolled]="scrolled()">
      <nav class="hdr-inner" aria-label="Landing navigation">
        <a routerLink="/" class="brand">
          <span class="logo"><mat-icon>explore</mat-icon></span>
          HiddenPath
        </a>
        <div class="nav-links">
          <button class="nav-link" (click)="scrollTo('features')">Features</button>
          <button class="nav-link" (click)="scrollTo('how-it-works')">How it works</button>
          <button class="nav-link" (click)="scrollTo('actors')">Travelers &amp; guides</button>
        </div>
        <div class="actions">
          @if (auth.authenticated()) {
            <span class="greeting">Hi, {{ auth.displayName() }}</span>
            <a mat-flat-button routerLink="/">Go to my space</a>
          } @else {
            <button mat-button (click)="auth.login('/')">Log in</button>
            <button mat-flat-button (click)="auth.register('/app/account')">Create account</button>
          }
        </div>
        <button class="burger" mat-icon-button [matMenuTriggerFor]="mobileMenu" aria-label="Open menu">
          <mat-icon>menu</mat-icon>
        </button>
        <mat-menu #mobileMenu="matMenu">
          <button mat-menu-item (click)="scrollTo('features')">Features</button>
          <button mat-menu-item (click)="scrollTo('how-it-works')">How it works</button>
          <button mat-menu-item (click)="scrollTo('actors')">Travelers &amp; guides</button>
          <hr/>
          @if (auth.authenticated()) {
            <a mat-menu-item routerLink="/">Go to my space</a>
          } @else {
            <button mat-menu-item (click)="auth.login('/')">Log in</button>
            <button mat-menu-item (click)="auth.register('/app/account')">Create account</button>
          }
        </mat-menu>
      </nav>
    </header>
  `,
  styles: `
    .hdr {
      position: fixed; top: 0; left: 0; right: 0; z-index: 100;
      background: transparent; transition: background .25s ease, border-color .25s ease, box-shadow .25s ease;
      border-bottom: 1px solid transparent;
    }
    .hdr.scrolled {
      background: rgba(255,255,255,.92);
      backdrop-filter: saturate(180%) blur(12px);
      border-bottom-color: var(--lp-border, #e7e9f0);
      box-shadow: 0 1px 4px rgba(16,24,40,.04);
    }
    .hdr-inner {
      max-width: 1200px; margin: 0 auto; padding: 0 24px; height: 64px;
      display: flex; align-items: center; gap: 12px;
    }
    .brand {
      display: inline-flex; align-items: center; gap: 10px; font-weight: 700;
      letter-spacing: -0.02em; text-decoration: none; color: var(--lp-ink, #101828); font-size: 17px;
    }
    .logo {
      width: 32px; height: 32px; border-radius: 10px; display: grid; place-items: center; color: #fff;
      background: linear-gradient(135deg, #2f6bff, #7a4cf0); box-shadow: 0 4px 12px -4px rgba(47,107,255,.6);
    }
    .logo mat-icon { font-size: 20px; width: 20px; height: 20px; }
    .nav-links { display: flex; gap: 4px; margin-left: 24px; }
    .nav-link {
      border: none; background: none; cursor: pointer; font-family: inherit;
      text-decoration: none; color: var(--lp-ink, #101828); font-size: 14px; font-weight: 500;
      padding: 6px 14px; border-radius: 999px; transition: background .15s;
    }
    .nav-link:hover { background: rgba(0,0,0,.05); }
    .actions { margin-left: auto; display: flex; align-items: center; gap: 8px; }
    .greeting { font-size: 14px; color: var(--lp-muted, #667085); }
    .burger { display: none; margin-left: auto; }
    hr { border: none; border-top: 1px solid var(--lp-border, #e7e9f0); margin: 4px 0; }
    @media (max-width: 600px) {
      .nav-links, .actions { display: none; }
      .burger { display: inline-flex; }
    }
    @media (min-width: 601px) and (max-width: 960px) {
      .nav-links { display: none; }
      .burger { display: inline-flex; }
      .actions { display: flex; }
    }
    @media (prefers-reduced-motion: reduce) {
      .hdr { transition: none; }
    }
  `,
})
export class LandingHeader implements OnInit {
  protected readonly auth = inject(AuthService);
  protected readonly scrolled = signal(false);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    if (typeof window === 'undefined') return;
    const onScroll = () => this.scrolled.set(window.scrollY > 20);
    window.addEventListener('scroll', onScroll, { passive: true });
    this.destroyRef.onDestroy(() => window.removeEventListener('scroll', onScroll));
    onScroll();
  }

  protected scrollTo(id: string): void {
    const behavior = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ? 'instant' as const : 'smooth' as const;
    document.getElementById(id)?.scrollIntoView({ behavior });
  }
}
