import { Component, inject, OnInit, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { CurrentUserStore } from '@ms/user-reputation';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { EmptyState } from '@shared/ui/empty-state';
import { PageHeader } from '@shared/ui/page-header';
import { ToastService } from '@shared/ui/toast.service';
import { ExperiencesApi } from '../data-access/experiences.api';
import { Experience } from '../data-access/models';
import { ExperienceStatusChip } from '../ui/experience-status';

/** GET /api/experiences?guideId=me, publish and delete. */
@Component({
  selector: 'app-my-experiences',
  imports: [CurrencyPipe, RouterLink, MatCardModule, MatButtonModule, MatIconModule, MatProgressSpinnerModule, PageHeader, EmptyState, ExperienceStatusChip],
  template: `
    <div class="page">
      <app-page-header title="My experiences" subtitle="Create, edit and publish your experiences">
        <a mat-flat-button routerLink="/app/experiences/new"><mat-icon>add</mat-icon> New experience</a>
      </app-page-header>
      @if (loading()) { <mat-spinner diameter="40" /> }
      @else if (items().length === 0) {
        <app-empty-state icon="tour" message="You have not created any experience yet." />
      } @else {
        <div class="grid">
          @for (e of items(); track e.id) {
            <mat-card class="card">
              <mat-card-header>
                <mat-card-title>{{ e.title }}</mat-card-title>
                <mat-card-subtitle>{{ e.city }} · {{ e.price | currency: 'EUR' }}</mat-card-subtitle>
              </mat-card-header>
              <mat-card-content><app-experience-status [status]="e.status" /></mat-card-content>
              <mat-card-actions align="end">
                <a mat-button [routerLink]="['/app/experiences', e.id]">View</a>
                <a mat-button [routerLink]="['/app/experiences', e.id, 'edit']">Edit</a>
                @if (e.status !== 'PUBLISHED') { <button mat-flat-button (click)="publish(e)">Publish</button> }
                <button mat-button (click)="remove(e)">Delete</button>
              </mat-card-actions>
            </mat-card>
          }
        </div>
      }
    </div>
  `,
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 16px; margin-top: 16px; } .card { display: flex; flex-direction: column; justify-content: space-between; }`,
})
export class MyExperiencesPage implements OnInit {
  private readonly api = inject(ExperiencesApi);
  private readonly me = inject(CurrentUserStore);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);

  protected readonly items = signal<Experience[]>([]);
  protected readonly loading = signal(true);

  async ngOnInit(): Promise<void> {
    try { await this.me.load(); } catch { /* handled by interceptor */ }
    const guideId = this.me.id();
    if (!guideId) { this.loading.set(false); return; }
    this.api.search({ guideId, size: 100, sort: 'title,asc' }).subscribe({
      next: (p) => { this.items.set(p.content); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  protected publish(e: Experience): void {
    this.api.publish(e.id).subscribe((updated) => {
      this.items.update((list) => list.map((x) => (x.id === updated.id ? updated : x)));
      this.toast.success('Experience updated');
    });
  }

  protected async remove(e: Experience): Promise<void> {
    const ok = await this.confirm.ask({
      title: 'Delete experience', message: `Delete "${e.title}"?`, confirmLabel: 'Delete', danger: true,
    });
    if (!ok) return;
    this.api.delete(e.id).subscribe(() => {
      this.items.update((list) => list.filter((x) => x.id !== e.id));
      this.toast.success('Experience deleted');
    });
  }
}