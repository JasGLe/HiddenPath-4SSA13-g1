import { Component, inject, OnInit, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { GuideApi } from '../data-access/guide.api';
import { Guide } from '../data-access/models';

@Component({
  selector: 'app-guide-dashboard',
  standalone: true,
  imports: [RouterLink, MatButtonModule, MatIconModule],
  template: `
    <main class="guide-page">
      <section class="guide-hero">
        <span class="guide-kicker">GUIDE SPACE</span>
        <h1>Welcome to your Guide Dashboard</h1>
        <p>Manage your guide profile and organize your availability.</p>

        <div class="guide-stat">
          <mat-icon>person</mat-icon>
          <div>
            <strong>{{ loading() ? '...' : guides().length }}</strong>
            <span>Guide profiles found</span>
          </div>
        </div>
      </section>

      @if (error()) {
        <div class="guide-error">
          <mat-icon>cloud_off</mat-icon>
          <span>Unable to load guide information.</span>
          <button mat-button type="button" (click)="reload()">Retry</button>
        </div>
      }

      <h2>Quick actions</h2>
      <section class="guide-grid">
        <a class="guide-card" routerLink="/app/guides/profile">
          <mat-icon>account_circle</mat-icon>
          <h3>My profile</h3>
          <p>View and manage your guide profile.</p>
          <span>Manage profile →</span>
        </a>

        <a class="guide-card" routerLink="/app/guides/availability">
          <mat-icon>calendar_month</mat-icon>
          <h3>Availability</h3>
          <p>Add available or blocked time slots.</p>
          <span>Manage availability →</span>
        </a>

        <a class="guide-card" routerLink="/app/guides/unavailability">
          <mat-icon>event_busy</mat-icon>
          <h3>Unavailability</h3>
          <p>Declare periods when you are unavailable.</p>
          <span>Manage periods →</span>
        </a>
      </section>
    </main>
  `,
  styles: `
    .guide-page { max-width: 1100px; margin: 0 auto; padding: 28px; color: var(--ex-ink, #172b4d); }
    .guide-hero { padding: 32px; border-radius: 22px; background: linear-gradient(125deg, #173b67, #236b82); color: white; }
    .guide-kicker { font-size: 12px; font-weight: 700; letter-spacing: 2px; opacity: .8; }
    h1 { font-size: clamp(26px, 4vw, 38px); margin: 12px 0; }
    .guide-hero p { opacity: .85; }
    .guide-stat { display: flex; align-items: center; gap: 12px; margin-top: 28px; }
    .guide-stat mat-icon { font-size: 30px; width: 30px; height: 30px; }
    .guide-stat div { display: flex; flex-direction: column; gap: 3px; }
    .guide-stat strong { font-size: 25px; }
    .guide-stat span { font-size: 13px; opacity: .8; }
    h2 { margin: 30px 0 16px; }
    .guide-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 18px; }
    .guide-card { display: block; padding: 24px; border: 1px solid #e2e8f0; border-radius: 18px; color: inherit; text-decoration: none; background: white; transition: transform .2s, box-shadow .2s; }
    .guide-card:hover { transform: translateY(-3px); box-shadow: 0 10px 28px #173b6718; }
    .guide-card mat-icon { color: #19a995; font-size: 30px; width: 30px; height: 30px; }
    .guide-card h3 { margin: 18px 0 8px; }
    .guide-card p { color: #64748b; min-height: 42px; }
    .guide-card span { color: #167d78; font-weight: 600; font-size: 13px; }
    .guide-error { display: flex; align-items: center; gap: 10px; margin-top: 20px; color: #b42318; }
    @media (max-width: 760px) { .guide-grid { grid-template-columns: 1fr; } .guide-page { padding: 16px; } }
  `,
})
export class GuideDashboardPage implements OnInit {
  private readonly api = inject(GuideApi);

  protected readonly guides = signal<Guide[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);

  ngOnInit(): void {
    this.reload();
  }

  protected reload(): void {
    this.loading.set(true);
    this.error.set(false);

    this.api.getAll().subscribe({
      next: (guides) => {
        this.guides.set(guides);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.error.set(true);
      },
    });
  }
}
