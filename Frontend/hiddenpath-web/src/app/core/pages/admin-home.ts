import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MENU_ITEMS } from '@core/layout/menu';

/** Back office landing: one card per admin section registered by the microservices. */
@Component({
  selector: 'app-admin-home',
  imports: [RouterLink, MatCardModule, MatIconModule],
  template: `
    <div class="page">
      <h1>Back office</h1>
      <div class="grid">
        @for (item of items(); track item.link) {
          <a mat-card [routerLink]="item.link" class="card">
            <mat-icon>{{ item.icon }}</mat-icon>
            <div><div class="label">{{ item.label }}</div><div class="muted">{{ item.group }}</div></div>
          </a>
        }
      </div>
    </div>
  `,
  styles: `
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 16px; }
    .card { display: flex; flex-direction: row; gap: 12px; align-items: center; padding: 16px; text-decoration: none; color: inherit; }
    .label { font-weight: 500; }
  `,
})
export class AdminHomePage {
  private readonly all = inject(MENU_ITEMS, { optional: true }) ?? [];
  protected readonly items = computed(() => this.all.flat().filter((i) => i.area === 'admin'));
}
