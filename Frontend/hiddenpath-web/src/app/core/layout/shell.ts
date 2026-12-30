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
      <a routerLink="/" class="brand"><span class="logo"><mat-icon>explore</mat-icon></span>HiddenPath</a>
      @if (area() === 'admin') { <span class="tag">Back office</span> }
      <span class="spacer"></span>
      @if (auth.hasRole('admin')) {
        @if (area() === 'admin') {
          <a mat-button routerLink="/app">Front office</a>
        } @else {
          <a mat-button routerLink="/admin">Back office</a>
        }
      }
      <button mat-button [matMenuTriggerFor]="userMenu" [attr.aria-label]="auth.displayName()"><mat-icon>account_circle</mat-icon> <span class="name">{{ auth.displayName() }}</span></button>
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
    .bar { gap: 8px; height: 64px; border-bottom: 1px solid #e7e9f0; background: rgba(255, 255, 255, 0.85);
      backdrop-filter: saturate(180%) blur(12px); color: #101828; position: relative; z-index: 2; }
    .brand { display: inline-flex; align-items: center; gap: 10px; font-weight: 700; letter-spacing: -0.02em; text-decoration: none; color: inherit; }
    .logo { width: 32px; height: 32px; border-radius: 10px; display: grid; place-items: center; color: #fff;
      background: linear-gradient(135deg, #2f6bff, #7a4cf0); box-shadow: 0 4px 12px -4px rgba(47, 107, 255, 0.6); }
    .logo mat-icon { font-size: 20px; width: 20px; height: 20px; }
    .tag { font-size: 12px; font-weight: 600; padding: 3px 10px; border-radius: 999px; background: #f0eaff; color: #7a4cf0; }
    .spacer { flex: 1; }
    .container { flex: 1; background: #f5f6fa; }
    .side { width: 280px; padding: 8px 12px; border-right: 1px solid #e7e9f0; background: #ffffff; }
    .group { font-size: 11px; font-weight: 600; text-transform: uppercase; letter-spacing: .06em; padding: 16px 12px 4px; color: #98a2b3; }
    .side a.mat-mdc-list-item { border-radius: 12px; margin: 2px 0; }
    .active { background: #e8efff; }
    .active, .active .mat-icon { color: #2f6bff !important; }
    .active span { color: #2f6bff; font-weight: 600; }
    .content { padding: 28px 32px; box-sizing: border-box; background: #f5f6fa; }
    @media (max-width: 600px) { .content { padding: 16px; } .tag, .name { display: none; } }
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
