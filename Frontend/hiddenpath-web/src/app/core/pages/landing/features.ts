import { Component, ChangeDetectionStrategy } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RevealOnScrollDirective } from './reveal-on-scroll.directive';

interface Feature {
  icon: string;
  title: string;
  desc: string;
  tone: string;
  toneSoft: string;
}

const FEATURES: Feature[] = [
  { icon: 'photo_camera', title: 'Experiences', desc: 'Browse curated local experiences by category, complete with photos and descriptions from guides who know the area best.', tone: 'var(--lp-blue)', toneSoft: 'var(--lp-blue-soft)' },
  { icon: 'event_available', title: 'Booking', desc: 'Book a spot with one click. Your guide confirms the reservation, and you can cancel or track attendance anytime.', tone: 'var(--lp-green)', toneSoft: 'var(--lp-green-soft)' },
  { icon: 'person_pin', title: 'Guides & availability', desc: 'Explore guide profiles, read about their expertise, and pick from their available time slots.', tone: 'var(--lp-amber)', toneSoft: 'var(--lp-amber-soft)' },
  { icon: 'map', title: 'Itineraries', desc: 'Generate a multi-stop itinerary for your trip. Combine experiences into a full-day plan with an optimized route.', tone: 'var(--lp-violet)', toneSoft: 'var(--lp-violet-soft)' },
  { icon: 'star_half', title: 'Reviews & reputation', desc: 'Rate experiences after attending. Guides earn levels and badges, and reports are moderated by our team.', tone: 'var(--lp-orange)', toneSoft: 'var(--lp-orange-soft)' },
  { icon: 'notifications_active', title: 'Notifications & emails', desc: 'Stay in the loop with booking updates, review alerts, and reputation digest emails delivered to your inbox.', tone: 'var(--lp-rose)', toneSoft: 'var(--lp-rose-soft)' },
];

@Component({
  selector: 'app-features',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatIconModule, RevealOnScrollDirective],
  template: `
    <section class="features" id="features" aria-labelledby="features-title">
      <div class="features-inner">
        <h2 id="features-title" class="section-title">Everything you need for your next adventure</h2>
        <p class="section-sub">Six microservices powering a seamless travel experience.</p>
        <div class="grid lp-stagger" appReveal>
          @for (f of features; track f.title) {
            <div class="card lp-lift">
              <div class="icon-tile" [style.background]="f.toneSoft" [style.color]="f.tone">
                <mat-icon>{{ f.icon }}</mat-icon>
              </div>
              <h3>{{ f.title }}</h3>
              <p>{{ f.desc }}</p>
            </div>
          }
        </div>
      </div>
    </section>
  `,
  styles: `
    .features { padding: 80px 24px; background: var(--lp-bg, #f5f6fa); }
    .features-inner { max-width: 1200px; margin: 0 auto; text-align: center; }
    .section-title {
      font-size: 32px; font-weight: 800; letter-spacing: -0.02em;
      color: var(--lp-ink, #101828); margin: 0 0 8px;
    }
    .section-sub {
      font-size: 16px; color: var(--lp-muted, #667085); margin: 0 0 48px;
    }
    .grid {
      display: grid; grid-template-columns: repeat(3, 1fr); gap: 24px; text-align: left;
    }
    .card {
      background: var(--lp-card, #fff); border: 1px solid var(--lp-border, #e7e9f0);
      border-radius: var(--lp-radius, 18px); padding: 28px; box-shadow: var(--lp-shadow);
    }
    .icon-tile {
      width: 48px; height: 48px; border-radius: 14px; display: grid; place-items: center; margin-bottom: 16px;
    }
    .icon-tile mat-icon { font-size: 24px; width: 24px; height: 24px; }
    h3 { margin: 0 0 8px; font-size: 17px; font-weight: 700; color: var(--lp-ink, #101828); }
    p { margin: 0; font-size: 14px; line-height: 1.6; color: var(--lp-muted, #667085); }
    @media (max-width: 960px) { .grid { grid-template-columns: repeat(2, 1fr); } }
    @media (max-width: 600px) {
      .grid { grid-template-columns: 1fr; }
      .features { padding: 56px 16px; }
      .section-title { font-size: 26px; }
    }
  `,
})
export class Features {
  protected readonly features = FEATURES;
}
