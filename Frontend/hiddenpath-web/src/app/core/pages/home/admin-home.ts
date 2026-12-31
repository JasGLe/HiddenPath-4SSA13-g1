import { Component, computed, inject, OnInit, signal, WritableSignal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { Observable } from 'rxjs';
import { MENU_ITEMS, MenuItem } from '@core/layout/menu';
import { Unavailable } from '@shared/ui/unavailable';
import { HomeApi } from './home.api';

/** undefined = still loading, null = its service cannot be reached. */
type Count = number | null | undefined;
interface Stop { label: string; link: string; queryParams?: Record<string, string>; count: Count; }

/** Back office home: what waits for a decision, as the stops of a trail, then every section. */
@Component({
  selector: 'app-admin-home',
  imports: [RouterLink, MatIconModule, Unavailable],
  template: `
    <div class="home">
      <section class="map">
        <h1>Back office</h1>
        <p class="lead" aria-live="polite">{{ summary() }}</p>
        <div class="trail">
          <svg viewBox="0 0 100 40" preserveAspectRatio="none" aria-hidden="true">
            <path d="M-2 30C4 30 6 8 12.5 8S29 32 37.5 32S54 8 62.5 8S78 32 87.5 32S97 24 103 16" /></svg>
          @for (s of stops(); track s.label) {
            <a class="stop" [routerLink]="s.link" [queryParams]="s.queryParams" [class.waiting]="s.count">
              <span class="mark" [class.loading]="s.count === undefined">
                @if (s.count) { {{ s.count > 99 ? '99+' : s.count }} }
                @else if (s.count === 0) { <mat-icon aria-hidden="true">check</mat-icon> }
                @else if (s.count === null) { <mat-icon aria-hidden="true">cloud_off</mat-icon> }
              </span>
              <span class="name">{{ s.label }}</span>
              <span class="state">{{ s.count ? 'Waiting' : s.count === 0 ? 'All done' : s.count === null ? 'Unavailable' : 'Loading' }}</span>
            </a>
          }
        </div>
      </section>

      <div class="areas">
        @for (a of areas(); track a.name) {
          <section class="area">
            <h2>{{ a.name }}</h2>
            @if (a.error) {
              <app-unavailable [title]="a.name + ' unavailable'" [service]="a.service" [error]="a.error" (retry)="load()" />
            } @else {
              <p class="fact">{{ a.fact }}</p>
              <ul>
                @for (i of a.items; track i.link) {
                  <li><a [routerLink]="i.link"><mat-icon aria-hidden="true">{{ i.icon }}</mat-icon>{{ i.label }}</a></li>
                }
              </ul>
            }
          </section>
        }
      </div>
    </div>
  `,
  styleUrls: ['./home.scss'],
  styles: `
    .trail { position: relative; display: grid; grid-template-columns: repeat(4, 1fr); margin-top: 20px; height: 176px; }
    svg { position: absolute; left: 0; top: 0; width: 100%; height: 100px; overflow: visible; }
    path { fill: none; stroke: #ea5a0c; stroke-width: 3px; stroke-dasharray: 2 9; stroke-linecap: round; vector-effect: non-scaling-stroke; }
    .stop { position: relative; display: flex; flex-direction: column; align-items: center; justify-self: center; align-self: start; gap: 2px;
      margin-top: -8px; padding: 0 8px; text-align: center; text-decoration: none; color: #101828; border-radius: 12px; }
    .stop:nth-of-type(even) { margin-top: 52px; }
    .mark { display: grid; place-items: center; min-width: 56px; height: 56px; box-sizing: border-box; padding: 4px 8px 0; margin-bottom: 6px;
      border-radius: 28px; border: 3px solid #fff; background: #fff; color: #12804a; font: 800 24px/1 Overpass, Roboto, sans-serif;
      box-shadow: 0 2px 8px rgba(23, 49, 125, .22); transition: transform .15s ease; }
    .mark mat-icon { margin-top: -4px; }
    .waiting .mark { background: #c94a05; color: #fff; }
    .mark.loading { background: #dfe7fb; }
    .stop:hover .mark { transform: scale(1.08); }
    .name { font-weight: 600; font-size: 15px; } .stop:hover .name { text-decoration: underline; text-underline-offset: 3px; }
    .state { font-size: 13px; color: #475467; } .waiting .state { color: #a83c00; font-weight: 500; }
    .areas { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 380px), 1fr)); gap: 20px; align-items: start; }
    .fact { margin: 4px 0 14px; color: #475467; }
    ul { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 4px 12px; }
    li a { display: flex; align-items: center; gap: 12px; margin: 0 -10px; padding: 11px 10px; border-radius: 10px; color: #101828; font-weight: 500; text-decoration: none; }
    li a:hover { background: #eef3ff; color: #1d4fd8; } li mat-icon { color: #2f6bff; }
    @media (max-width: 700px) {
      .trail { grid-template-columns: 1fr; height: auto; gap: 14px; }
      .trail::before { content: ''; position: absolute; left: 26px; top: 20px; bottom: 20px; border-left: 3px dotted #ea5a0c; }
      svg { display: none; }
      .stop, .stop:nth-of-type(even) { display: grid; grid-template-columns: 56px auto; column-gap: 14px; justify-self: start; margin: 0; padding: 0; text-align: left; }
      .mark { grid-row: span 2; margin: 0; } .name { align-self: end; }
    }
    @media (prefers-reduced-motion: reduce) { .stop:hover .mark { transform: none; } }
  `,
})
export class AdminHomePage implements OnInit {
  private readonly api = inject(HomeApi);
  private readonly menu = (inject(MENU_ITEMS, { optional: true }) ?? []).flat()
    .filter((i) => i.area === 'admin').sort((a, b) => (a.order ?? 0) - (b.order ?? 0));

  private readonly users = signal<Count>(undefined);
  private readonly reports = signal<Count>(undefined);
  private readonly applications = signal<Count>(undefined);
  private readonly appeals = signal<Count>(undefined);
  private readonly toModerate = signal<Count>(undefined);
  private readonly published = signal<Count>(undefined);
  private readonly reputationError = signal<unknown>(null);
  private readonly experienceError = signal<unknown>(null);

  protected readonly stops = computed<Stop[]>(() => [
    { label: 'Reports', link: '/admin/reputation/reports', queryParams: { status: 'PENDING' }, count: this.reports() },
    { label: 'Guide applications', link: '/admin/reputation/guide-applications', count: this.applications() },
    { label: 'Suspension appeals', link: '/admin/reputation/appeals', count: this.appeals() },
    { label: 'Experiences to moderate', link: '/admin/experiences', count: this.toModerate() },
  ]);

  protected readonly summary = computed(() => {
    const counts = this.stops().map((s) => s.count);
    if (counts.includes(undefined)) return 'Checking what is waiting for you.';
    const total = counts.reduce<number>((n, c) => n + (c ?? 0), 0);
    const missing = counts.includes(null) ? ' Some of the work could not be checked.' : '';
    if (total === 0) return missing ? missing.trim() : 'Nothing is waiting for a decision.';
    return `${total} ${total === 1 ? 'item is' : 'items are'} waiting for a decision.${missing}`;
  });

  protected readonly areas = computed(() => {
    const groups = new Map<string, MenuItem[]>();
    for (const i of this.menu) groups.set(i.group ?? 'Other', [...(groups.get(i.group ?? 'Other') ?? []), i]);
    return [...groups].map(([name, items]) => {
      const experiences = items[0].link.startsWith('/admin/experiences');
      const n = experiences ? this.published() : this.users();
      const what = experiences ? (n === 1 ? 'experience is published' : 'experiences are published')
        : (n === 1 ? 'person has a profile' : 'people have a profile');
      return {
        name, items, service: experiences ? 'experience' : 'reputation',
        error: experiences ? this.experienceError() : this.reputationError(),
        fact: n == null ? '\u00a0' : `${n} ${what}.`,
      };
    });
  });

  ngOnInit(): void { this.load(); }

  load(): void {
    this.reputationError.set(null);
    this.experienceError.set(null);
    this.read(this.api.userCount(), this.users, this.reputationError);
    this.read(this.api.pendingReports(), this.reports, this.reputationError);
    this.read(this.api.pendingApplications(), this.applications, this.reputationError);
    this.read(this.api.pendingAppeals(), this.appeals, this.reputationError);
    this.read(this.api.experienceCount('PENDING_REVIEW'), this.toModerate, this.experienceError);
    this.read(this.api.experienceCount('PUBLISHED'), this.published, this.experienceError);
  }

  private read(call: Observable<number>, into: WritableSignal<Count>, error: WritableSignal<unknown>): void {
    call.subscribe({ next: (n) => into.set(n), error: (e) => { into.set(null); error.set(e); } });
  }
}
