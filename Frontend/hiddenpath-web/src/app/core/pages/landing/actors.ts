import { Component, ChangeDetectionStrategy, inject, signal, DestroyRef, OnInit } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '@core/auth/auth.service';
import { RevealOnScrollDirective } from './reveal-on-scroll.directive';

interface Actor {
  key: 'traveler' | 'guide';
  title: string;
  pitch: string;
  benefits: { icon: string; text: string }[];
  avatarColor: string;
  avatarIcon: string;
}

const ACTORS: Actor[] = [
  {
    key: 'traveler', title: 'Traveler', pitch: 'Find authentic experiences that make every trip unforgettable.',
    avatarColor: '#2f6bff', avatarIcon: 'luggage',
    benefits: [
      { icon: 'search', text: 'Find unique local experiences by category and location' },
      { icon: 'event_available', text: 'Book with a guide in a few clicks' },
      { icon: 'map', text: 'Plan multi-stop itineraries for your trip' },
      { icon: 'rate_review', text: 'Leave reviews and help the community' },
      { icon: 'notifications', text: 'Get notified about booking updates and new experiences' },
    ],
  },
  {
    key: 'guide', title: 'Guide', pitch: 'Share your passion and build a reputation as a local expert.',
    avatarColor: '#7a4cf0', avatarIcon: 'record_voice_over',
    benefits: [
      { icon: 'how_to_reg', text: 'Apply and get approved by our team' },
      { icon: 'add_circle', text: 'Publish experiences and manage your availability' },
      { icon: 'calendar_month', text: 'Manage bookings and track attendance' },
      { icon: 'military_tech', text: 'Build reputation with levels and badges' },
      { icon: 'feedback', text: 'Receive traveler feedback to improve your offer' },
    ],
  },
];

@Component({
  selector: 'app-actors',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, MatIconModule, RevealOnScrollDirective],
  template: `
    <section class="actors" id="actors" aria-labelledby="actors-title">
      <div class="actors-inner" appReveal>
        <h2 id="actors-title" class="section-title">Built for two roles</h2>
        <p class="section-sub">Whether you explore or lead, HiddenPath has you covered. Moderated by our team.</p>
        <div class="toggle" role="tablist" aria-label="Choose role"
             (mouseenter)="pauseRotation()" (mouseleave)="resumeRotation()"
             (focusin)="pauseRotation()" (focusout)="resumeRotation()">
          @for (a of actors; track a.key) {
            <button role="tab" class="tab" [class.active]="active() === a.key"
                    [attr.aria-selected]="active() === a.key"
                    [attr.aria-controls]="'panel-' + a.key"
                    [id]="'tab-' + a.key"
                    (click)="select(a.key)">{{ a.title }}</button>
          }
        </div>
        @for (a of actors; track a.key) {
          @if (active() === a.key) {
            <div class="panel" role="tabpanel" [id]="'panel-' + a.key" [attr.aria-labelledby]="'tab-' + a.key">
              <div class="panel-inner">
                <div class="avatar" [style.background]="a.avatarColor" aria-hidden="true">
                  <mat-icon class="avatar-icon">{{ a.avatarIcon }}</mat-icon>
                </div>
                <div class="panel-text">
                  <h3>{{ a.title }}</h3>
                  <p class="pitch">{{ a.pitch }}</p>
                  <ul class="benefits lp-stagger" appReveal>
                    @for (b of a.benefits; track b.text) {
                      <li>
                        <mat-icon class="b-icon">{{ b.icon }}</mat-icon>
                        <span>{{ b.text }}</span>
                      </li>
                    }
                  </ul>
                  <button mat-flat-button (click)="auth.register('/app/account')">
                    {{ a.key === 'traveler' ? 'Start exploring' : 'Become a guide' }}
                  </button>
                </div>
              </div>
            </div>
          }
        }
      </div>
    </section>
  `,
  styles: `
    .actors { padding: 80px 24px; background: var(--lp-bg, #f5f6fa); }
    .actors-inner { max-width: 900px; margin: 0 auto; text-align: center; }
    .section-title {
      font-size: 32px; font-weight: 800; letter-spacing: -0.02em;
      color: var(--lp-ink, #101828); margin: 0 0 8px;
    }
    .section-sub { font-size: 16px; color: var(--lp-muted, #667085); margin: 0 0 32px; }
    .toggle {
      display: inline-flex; gap: 2px; padding: 4px; border-radius: 999px; background: #eceef3; margin-bottom: 40px;
    }
    .tab {
      border: none; cursor: pointer; font: 600 14px/1 Roboto, sans-serif; padding: 10px 28px;
      border-radius: 999px; background: transparent; color: var(--lp-muted, #667085); transition: all .2s;
    }
    .tab.active {
      background: #fff; color: var(--lp-ink, #101828); box-shadow: 0 1px 3px rgba(16,24,40,.12);
    }
    .tab:focus-visible { outline: 2px solid var(--lp-blue, #2f6bff); outline-offset: 2px; }
    .panel { animation: lpFadeIn .3s ease-out; }
    @keyframes lpFadeIn { from { opacity: 0; transform: translateY(8px); } to { opacity: 1; transform: none; } }
    .panel-inner { display: flex; align-items: flex-start; gap: 40px; text-align: left; }
    .avatar {
      width: 100px; height: 100px; border-radius: 50%; display: grid; place-items: center; flex-shrink: 0;
      animation: lpBob 3s ease-in-out infinite;
    }
    .avatar-icon { font-size: 48px; width: 48px; height: 48px; color: #fff; }
    @keyframes lpBob { 0%,100% { transform: translateY(0); } 50% { transform: translateY(-6px); } }
    h3 { margin: 0 0 6px; font-size: 22px; font-weight: 700; color: var(--lp-ink, #101828); }
    .pitch { font-size: 15px; color: var(--lp-muted, #667085); margin: 0 0 20px; }
    .benefits { list-style: none; padding: 0; margin: 0 0 24px; display: flex; flex-direction: column; gap: 12px; }
    .benefits li { display: flex; align-items: center; gap: 10px; font-size: 14px; color: var(--lp-ink, #101828); }
    .b-icon { font-size: 20px; width: 20px; height: 20px; color: var(--lp-blue, #2f6bff); flex-shrink: 0; }
    @media (max-width: 600px) {
      .actors { padding: 56px 16px; }
      .section-title { font-size: 26px; }
      .panel-inner { flex-direction: column; align-items: center; text-align: center; }
      .benefits li { justify-content: center; }
    }
    @media (prefers-reduced-motion: reduce) {
      .avatar { animation: none !important; }
      .panel { animation: none !important; }
    }
  `,
})
export class Actors implements OnInit {
  protected readonly auth = inject(AuthService);
  protected readonly actors = ACTORS;
  protected readonly active = signal<'traveler' | 'guide'>('traveler');
  private readonly destroyRef = inject(DestroyRef);
  private timerId: ReturnType<typeof setInterval> | null = null;
  private reducedMotion = false;

  ngOnInit(): void {
    if (typeof window === 'undefined') return;
    this.reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (!this.reducedMotion) this.startRotation();
  }

  protected select(key: 'traveler' | 'guide'): void {
    this.active.set(key);
  }

  protected pauseRotation(): void { this.clearTimer(); }
  protected resumeRotation(): void {
    if (!this.reducedMotion) this.startRotation();
  }

  private startRotation(): void {
    this.clearTimer();
    this.timerId = setInterval(() => {
      this.active.update((v) => (v === 'traveler' ? 'guide' : 'traveler'));
    }, 6000);
    this.destroyRef.onDestroy(() => this.clearTimer());
  }

  private clearTimer(): void {
    if (this.timerId !== null) { clearInterval(this.timerId); this.timerId = null; }
  }
}
