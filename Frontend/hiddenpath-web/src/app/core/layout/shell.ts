import { Component, computed, inject, input } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatListModule } from '@angular/material/list';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatMenuModule } from '@angular/material/menu';
import { BreakpointObserver } from '@angular/cdk/layout';
import { toSignal } from '@angular/core/rxjs-interop';
import { map } from 'rxjs';
import { AuthService } from '@core/auth/auth.service';
import { MENU_ITEMS, MenuItem } from './menu';

interface MenuGroup { name: string; items: MenuItem[]; }

/** Layout used by both areas: toolbar + side menu built from every microservice's MenuItems. */
@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MatToolbarModule, MatSidenavModule, MatListModule,
    MatIconModule, MatButtonModule, MatMenuModule],
  template: `
    <mat-toolbar class="bar" [class.admin]="area() === 'admin'">
      @if (handset()) {
        <button mat-icon-button aria-label="Menu" (click)="nav.toggle()"><mat-icon>menu</mat-icon></button>
      }
      <a routerLink="/" class="brand">HiddenPath</a>
      @if (area() === 'admin') { <span class="tag">Back office</span> }
      <span class="spacer"></span>
      @if (auth.hasRole('admin')) {
        @if (area() === 'admin') {
          <a mat-button routerLink="/app">Front office</a>
        } @else {
          <a mat-button routerLink="/admin">Back office</a>
        }
      }
      <button mat-button [matMenuTriggerFor]="userMenu"><mat-icon>account_circle</mat-icon> {{ auth.displayName() }}</button>
      <mat-menu #userMenu="matMenu">
        <a mat-menu-item [href]="auth.accountUrl()" target="_blank" rel="noopener">Keycloak account</a>
        <button mat-menu-item (click)="auth.logout()">Log out</button>
      </mat-menu>
    </mat-toolbar>
    <mat-sidenav-container class="container">
      <mat-sidenav #nav [mode]="handset() ? 'over' : 'side'" [opened]="!handset()" class="side">
        @for (g of groups(); track g.name) {
          <div class="group">{{ g.name }}</div>
          <mat-nav-list>
            @for (item of g.items; track item.link) {
              <a mat-list-item [routerLink]="item.link" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: exact(item) }"
                 (click)="handset() && nav.close()">
                <mat-icon matListItemIcon>{{ item.icon }}</mat-icon>
                <span matListItemTitle>{{ item.label }}</span>
              </a>
            }
          </mat-nav-list>
        }
      </mat-sidenav>
      <mat-sidenav-content class="content"><router-outlet /></mat-sidenav-content>
    </mat-sidenav-container>
  `,
  styles: `
    :host { display: flex; flex-direction: column; height: 100vh; }
    .bar { gap: 8px; border-bottom: 1px solid var(--mat-sys-outline-variant); background: var(--mat-sys-surface); }
    .bar.admin { background: var(--mat-sys-inverse-surface); color: var(--mat-sys-inverse-on-surface); }
    .bar.admin a, .bar.admin button { color: inherit; }
    .brand { font-weight: 700; text-decoration: none; color: inherit; }
    .tag { font-size: 12px; padding: 2px 8px; border-radius: 4px; background: var(--mat-sys-tertiary); color: var(--mat-sys-on-tertiary); }
    .spacer { flex: 1; }
    .container { flex: 1; }
    .side { width: 250px; padding-top: 8px; }
    .group { font-size: 12px; font-weight: 500; text-transform: uppercase; letter-spacing: .04em; padding: 12px 16px 0; color: var(--mat-sys-on-surface-variant); }
    .active { background: var(--mat-sys-secondary-container); }
    .content { padding: 24px 32px; box-sizing: border-box; }
    @media (max-width: 600px) { .content { padding: 16px; } }
  `,
})
export class Shell {
  readonly area = input.required<'front' | 'admin'>();
  protected readonly auth = inject(AuthService);
  private readonly all = inject(MENU_ITEMS, { optional: true }) ?? [];
  protected readonly handset = toSignal(
    inject(BreakpointObserver).observe('(max-width: 800px)').pipe(map((r) => r.matches)), { initialValue: false });

  /** A link that is the parent of another menu link is only active on its own page. */
  protected exact(item: MenuItem): boolean {
    return this.all.flat().some((i) => i.link.startsWith(item.link + '/'));
  }

  protected readonly groups = computed<MenuGroup[]>(() => {
    const items = this.all.flat()
      .filter((i) => i.area === this.area() && this.auth.hasAnyRole(i.roles ?? [])
        && !(i.hideForRoles ?? []).some((r) => this.auth.roles().includes(r)))
      .sort((a, b) => (a.order ?? 0) - (b.order ?? 0));
    const byGroup = new Map<string, MenuItem[]>();
    for (const i of items) {
      const name = i.group ?? '';
      byGroup.set(name, [...(byGroup.get(name) ?? []), i]);
    }
    return [...byGroup].map(([name, list]) => ({ name, items: list }));
  });
}
