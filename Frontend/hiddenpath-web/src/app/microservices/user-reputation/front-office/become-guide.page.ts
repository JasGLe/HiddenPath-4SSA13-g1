import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Router } from '@angular/router';
import { FormBuilder } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { AuthService } from '@core/auth/auth.service';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { ToastService } from '@shared/ui/toast.service';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { GuideApplication } from '../data-access/models';
import { guideApplicationForm } from '../data-access/guide-application.form';
import { applicationStatusTone } from '../data-access/levels';
import { GuideApplicationForm } from '../ui/guide-application-form';

/** Apply to become a guide, follow the application, and switch to the guide space once approved. */
@Component({
  selector: 'app-become-guide',
  imports: [DatePipe, MatCardModule, MatButtonModule, MatIconModule, MatProgressSpinnerModule, PageHeader, StatusChip, GuideApplicationForm],
  template: `
    <div class="page">
      <app-page-header title="Become a guide" subtitle="Share the hidden places you know with travelers" />
      @if (loading()) { <mat-spinner diameter="40" /> }
      @else if (auth.hasRole('guide')) {
        <mat-card class="card">
          <h2><mat-icon>verified</mat-icon> You are a guide</h2>
          <p>Your guide space is open.</p>
          <div><button mat-flat-button (click)="goGuide()">Open my guide space</button></div>
        </mat-card>
      } @else {
        @if (last(); as a) {
          <mat-card class="card">
            <div class="line"><h2>Your application</h2><app-status-chip [value]="a.status" [tone]="tone(a.status)" /></div>
            <p class="muted">Sent {{ a.createdAt | date: 'medium' }} · {{ a.city }} · {{ a.languages }}</p>
            @switch (a.status) {
              @case ('PENDING') { <p>An admin is reviewing your application. You will get a notification when it is decided.</p> }
              @case ('APPROVED') {
                <p>Your application was approved.</p>
                <div><button mat-flat-button (click)="activate()" [disabled]="busy()">Open my guide space</button></div>
              }
              @case ('REJECTED') { <p>Your application was not accepted. You can send a new one below.</p> }
            }
            @if (a.adminNote) { <p class="note"><b>Note from the team:</b> {{ a.adminNote }}</p> }
          </mat-card>
        }
        @if (!last() || last()!.status === 'REJECTED') {
          <mat-card class="card">
            <h2>{{ last() ? 'New application' : 'Apply' }}</h2>
            <app-guide-application-form [form]="form" />
            <div class="actions"><button mat-flat-button (click)="apply()" [disabled]="form.invalid || busy()">Send application</button></div>
          </mat-card>
        }
      }
    </div>
  `,
  styles: `
    .card { padding: 24px; display: flex; flex-direction: column; gap: 8px; }
    h2 { margin: 0; font-size: 18px; display: flex; align-items: center; gap: 8px; }
    .line { display: flex; align-items: center; gap: 12px; } p { margin: 0; }
    .note { padding: 12px; border-radius: 8px; background: var(--mat-sys-surface-container); }
    .actions { display: flex; justify-content: flex-end; }
  `,
})
export class BecomeGuidePage implements OnInit {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(GuideApplicationsApi);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  protected readonly form = guideApplicationForm(inject(FormBuilder));
  protected readonly last = signal<GuideApplication | null>(null);
  protected readonly loading = signal(true);
  protected readonly busy = signal(false);
  protected readonly tone = applicationStatusTone;

  ngOnInit(): void {
    this.api.mine().subscribe({
      next: (a) => {
        this.last.set(a);
        this.loading.set(false);
        // Approved while logged in: the current token has no guide role yet, get a fresh one.
        if (a?.status === 'APPROVED' && !this.auth.hasRole('guide')) this.activate();
      },
      error: () => this.loading.set(false),
    });
  }

  apply(): void {
    this.busy.set(true);
    this.api.apply(this.form.getRawValue()).subscribe({
      next: (a) => { this.last.set(a); this.form.reset(); this.busy.set(false); this.toast.success('Application sent'); },
      error: () => this.busy.set(false),
    });
  }

  async activate(): Promise<void> {
    this.busy.set(true);
    try {
      await this.auth.refreshToken();
      if (this.auth.hasRole('guide')) {
        this.toast.success('Welcome, guide!');
      } else {
        this.toast.error('Your guide role is not active yet. Log out and in again.');
      }
    } finally {
      this.busy.set(false);
    }
  }

  goGuide(): void { this.router.navigateByUrl('/app/account/guide'); }
}
