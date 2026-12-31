import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { forkJoin, switchMap } from 'rxjs';
import { AuthService } from '@core/auth/auth.service';
import { Unavailable } from '@shared/ui/unavailable';
import { HomeApi, HomeExperience } from './home.api';

interface Row { icon: string; title: string; text: string; link: string; alert?: boolean; }

const APPLICATION: Record<string, string> = {
  PENDING: 'Your application is being reviewed',
  APPROVED: 'Approved. Open your guide space',
  REJECTED: 'Not accepted this time. You can apply again',
};

/** Front office home: search, a few published experiences, and what is new for this traveler or guide. */
@Component({
  selector: 'app-front-home',
  imports: [CurrencyPipe, FormsModule, RouterLink, MatButtonModule, MatIconModule, Unavailable],
  template: `
    <div class="home">
      <section class="map">
        <svg viewBox="0 0 420 200" aria-hidden="true">
          <path d="M6 190C70 150 50 96 118 92S196 150 262 126S300 40 392 34" />
          <circle cx="118" cy="92" r="7" /><circle cx="262" cy="126" r="7" />
          <g transform="translate(392 34)"><path class="pin" d="M0 0C-8 -11 -14 -17 -14 -25A14 14 0 1 1 14 -25C14 -17 8 -11 0 0Z" /><circle class="eye" cy="-25" r="5" /></g>
        </svg>
        <h1>Where to next{{ name() ? ', ' + name() : '' }}?</h1>
        <p class="lead">Find a place only locals know, with the guide who will take you there.</p>
        <form (ngSubmit)="search()" role="search">
          <label class="field"><mat-icon aria-hidden="true">search</mat-icon>
            <input name="q" [(ngModel)]="q" placeholder="Food tour, hike, workshop" aria-label="What do you want to do?" /></label>
          <label class="field city"><mat-icon aria-hidden="true">place</mat-icon>
            <input name="city" [(ngModel)]="city" placeholder="Any city" aria-label="City" /></label>
          <button mat-flat-button type="submit">Search experiences</button>
        </form>
      </section>

      <div class="cols">
        <section class="area" aria-labelledby="exp">
          <div class="head"><h2 id="exp">Experiences from local guides</h2><a routerLink="/app/experiences">See all</a></div>
          @if (expError()) {
            <app-unavailable title="Experiences unavailable" service="experience" [error]="expError()" (retry)="loadExperiences()" />
          } @else {
            @if (experiences(); as list) {
              @for (e of list; track e.id) {
                <a class="exp" [routerLink]="['/app/experiences', e.id]">
                  <span class="cover">
                    @if (e.coverImageUrl && !broken().has(e.id)) { <img [src]="e.coverImageUrl" alt="" (error)="hide(e.id)" /> }
                    @else { <mat-icon aria-hidden="true">landscape</mat-icon> }
                  </span>
                  <span class="what"><b>{{ e.title }}</b><span>{{ e.city }}{{ e.categoryName ? ', ' + e.categoryName.toLowerCase() : '' }}</span></span>
                  <span class="price"><b>{{ e.price | currency: 'EUR' }}</b><span>{{ duration(e.durationMinutes) }}</span></span>
                </a>
              } @empty { <p class="none">No experience is published yet. Come back soon.</p> }
            } @else { @for (_ of [1, 2, 3]; track $index) { <div class="ur-skel wait"></div> } }
          }
        </section>

        <section class="area" aria-labelledby="you">
          <h2 id="you">For you</h2>
          <ul>
            @for (r of rows(); track r.title) {
              <li><a [routerLink]="r.link" [class.alert]="r.alert"><mat-icon aria-hidden="true">{{ r.icon }}</mat-icon>
                <span class="what"><b>{{ r.title }}</b><span>{{ r.text }}</span></span></a></li>
            }
          </ul>
        </section>
      </div>
    </div>
  `,
  styleUrls: ['./home.scss'],
  styles: `
    .map { position: relative; overflow: hidden; padding-block: 44px 40px; }
    .map > :not(svg) { position: relative; }
    svg { position: absolute; right: 28px; top: 14px; width: 400px; overflow: visible; }
    svg path { fill: none; stroke: #ea5a0c; stroke-width: 3px; stroke-dasharray: 2 9; stroke-linecap: round; }
    svg circle { fill: #fff; stroke: #ea5a0c; stroke-width: 3px; }
    svg .pin { fill: #ea5a0c; stroke: none; } svg .eye { stroke: none; }
    .lead { max-width: 46ch; }
    form { display: flex; flex-wrap: wrap; gap: 8px; max-width: 760px; margin-top: 26px; padding: 8px; border-radius: 16px; background: #fff; box-shadow: 0 6px 24px -8px rgba(23, 49, 125, .3); }
    .field { flex: 2 1 200px; display: flex; align-items: center; gap: 8px; padding: 0 12px; border-radius: 10px; color: #667085; }
    .field.city { flex: 1 1 130px; } .field:focus-within { box-shadow: inset 0 0 0 2px #2f6bff; }
    input { flex: 1; min-width: 0; height: 44px; border: 0; outline: 0; background: none; font: 400 16px Roboto, sans-serif; color: #101828; }
    input::placeholder { color: #667085; }
    form button { height: 44px; border-radius: 10px; }
    .cols { display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 3fr); gap: 20px; align-items: start; }
    .head { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; margin-bottom: 8px; }
    .head a { color: #1d4fd8; font-weight: 500; white-space: nowrap; }
    .exp { display: flex; align-items: center; gap: 18px; margin: 0 -12px; padding: 12px; border-radius: 12px; color: #101828; text-decoration: none; }
    .exp:hover, li a:hover { background: #eef3ff; }
    .cover { display: grid; place-items: center; flex: none; width: 132px; height: 88px; overflow: hidden; border-radius: 10px; background: #dbe6ff; color: #6b8be0; }
    .cover img { width: 100%; height: 100%; object-fit: cover; }
    .what { flex: 1; min-width: 0; } .what, .price { display: flex; flex-direction: column; gap: 3px; }
    .what b { font-size: 16px; font-weight: 600; overflow-wrap: anywhere; } .what span, .price span { font-size: 14px; color: #475467; }
    .price { align-items: flex-end; white-space: nowrap; }
    .wait { height: 88px; margin: 12px 0; } .none { color: #475467; }
    ul { list-style: none; margin: 8px 0 0; padding: 0; }
    li a { display: flex; align-items: center; gap: 14px; margin: 0 -12px; padding: 11px 12px; border-radius: 12px; color: #101828; text-decoration: none; }
    li mat-icon { color: #2f6bff; flex: none; } .alert mat-icon, .alert .what span { color: #b34104; }
    @media (max-width: 1100px) { svg { opacity: .35; } .cols { grid-template-columns: 1fr; } }
    @media (max-width: 600px) { svg { display: none; } form button { flex: 1 1 100%; } .cover { width: 84px; height: 64px; } .exp { gap: 12px; } }
  `,
})
export class FrontHomePage implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly api = inject(HomeApi);
  private readonly router = inject(Router);
  protected q = '';
  protected city = '';
  protected readonly name = computed(() => this.auth.displayName().split(' ')[0]);
  protected readonly experiences = signal<HomeExperience[] | null>(null);
  protected readonly expError = signal<unknown>(null);
  protected readonly broken = signal<ReadonlySet<string>>(new Set());

  // Extras: a row keeps its general text when its service does not answer.
  private readonly noProfile = signal(false);
  private readonly unread = signal(0);
  private readonly application = signal<string | null>(null);
  private readonly reputation = signal<string | null>(null);
  private readonly mine = signal<string | null>(null);

  protected readonly rows = computed<Row[]>(() => {
    const guide = this.auth.hasRole('guide');
    const traveler = this.auth.hasRole('traveler');
    const n = this.unread();
    const rows: Row[] = [];
    if (this.noProfile()) {
      rows.push({ icon: 'person_add', title: 'Complete your profile', text: 'It takes a minute, then your account is ready', link: '/app/account/onboarding', alert: true });
    }
    rows.push({ icon: 'notifications', title: 'Notifications', text: n ? `${n} unread` : 'News about your account and trips', link: '/app/experiences/notifications', alert: n > 0 });
    if (guide) {
      rows.push({ icon: 'tour', title: 'My experiences', text: this.mine() ?? 'Create and edit what you offer', link: '/app/experiences/mine' });
      rows.push({ icon: 'workspace_premium', title: 'My reputation', text: this.reputation() ?? 'Your rating and trust level', link: '/app/account/guide' });
    }
    if (traveler) {
      rows.push({ icon: 'rate_review', title: 'Experiences to review', text: 'Tell other travelers how it went', link: '/app/account/traveler/to-review' });
      if (!guide) {
        rows.push({ icon: 'hiking', title: 'Become a guide', text: APPLICATION[this.application() ?? ''] ?? 'Show travelers the places you know', link: '/app/account/become-guide' });
      }
    }
    if (!this.noProfile()) rows.push({ icon: 'person', title: 'My profile', text: 'What others see about you', link: '/app/account/profile' });
    return rows;
  });

  ngOnInit(): void {
    this.loadExperiences();
    const ignore = () => undefined;
    this.api.unread().subscribe({ next: (n) => this.unread.set(n), error: ignore });
    if (this.auth.hasRole('guide')) {
      forkJoin([this.api.myExperienceCount('PUBLISHED'), this.api.myExperienceCount('DRAFT')])
        .subscribe({ next: ([p, d]) => this.mine.set(`${p} published, ${d} draft${d === 1 ? '' : 's'}`), error: ignore });
      this.api.me().pipe(switchMap((u) => this.api.reputation(u.id))).subscribe({
        next: (r) => this.reputation.set(r.totalReviews
          ? `${r.averageRating.toFixed(1)} out of 5 from ${r.totalReviews} review${r.totalReviews === 1 ? '' : 's'}` : 'No review yet'),
        error: (e) => this.checkProfile(e),
      });
    } else {
      this.api.me().subscribe({ error: (e) => this.checkProfile(e) });
      if (this.auth.hasRole('traveler')) {
        this.api.application().subscribe({ next: (a) => this.application.set(a?.status ?? null), error: ignore });
      }
    }
  }

  loadExperiences(): void {
    this.expError.set(null);
    this.api.published(4).subscribe({ next: (l) => this.experiences.set(l), error: (e) => this.expError.set(e) });
  }

  search(): void {
    void this.router.navigate(['/app/experiences'], { queryParams: { q: this.q.trim() || null, city: this.city.trim() || null } });
  }

  protected hide(id: string): void { this.broken.update((s) => new Set(s).add(id)); }

  protected duration(minutes: number): string {
    const h = Math.floor(minutes / 60), m = minutes % 60;
    return h ? `${h} h${m ? ` ${m} min` : ''}` : `${m} min`;
  }

  private checkProfile(e: unknown): void {
    this.noProfile.set(e instanceof HttpErrorResponse && e.status === 404);
  }
}
