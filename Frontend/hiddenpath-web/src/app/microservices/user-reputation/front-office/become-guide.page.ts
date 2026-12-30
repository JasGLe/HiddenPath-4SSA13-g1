import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Router } from '@angular/router';
import { FormBuilder } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '@core/auth/auth.service';
import { PageHeader } from '@shared/ui/page-header';
import { StatusChip } from '@shared/ui/status-chip';
import { Unavailable } from '@shared/ui/unavailable';
import { ToastService } from '@shared/ui/toast.service';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { GuideApplication } from '../data-access/models';
import { guideApplicationForm } from '../data-access/guide-application.form';
import { applicationStatusTone, label } from '../data-access/levels';
import { GuideApplicationForm } from '../ui/guide-application-form';

/** Apply to become a guide, follow the application, and switch to the guide space once approved. */
@Component({
  selector: 'app-become-guide',
  imports: [DatePipe, MatButtonModule, MatIconModule, PageHeader, StatusChip, GuideApplicationForm, Unavailable],
  template: `
    <div class="ur-page narrow">
      <app-page-header title="Become a guide" subtitle="Share the hidden places you know with travelers" />
      @if (loading()) { <div class="ur-skel" style="height: 220px"></div> }
      @else if (auth.hasRole('guide')) {
        <section class="ur-hero done">
          <span class="ur-icon-tile ur-tone-green big"><mat-icon>verified</mat-icon></span>
          <div><h2>You are a guide 🎉</h2><p class="ur-muted">Your guide space is open. Travelers can now find you.</p></div>
          <button mat-flat-button (click)="goGuide()">Open my guide space <mat-icon iconPositionEnd>arrow_forward</mat-icon></button>
        </section>
      } @else if (error()) {
        <div class="ur-card"><app-unavailable title="Your guide application is unavailable" service="reputation" [error]="error()" (retry)="ngOnInit()" /></div>
      } @else {
        @if (last(); as a) {
          <section class="ur-card ur-pad">
            <div class="ur-card-head"><h2 class="ur-title">Your application</h2>
              <app-status-chip [value]="a.status" [label]="pretty(a.status)" [tone]="tone(a.status)" /></div>
            <ol class="steps">
              <li class="ok"><span class="dot"><mat-icon>send</mat-icon></span><div><b>Sent</b><span class="ur-muted">{{ a.createdAt | date: 'd MMM y, HH:mm' }}</span></div></li>
              <li [class.ok]="a.status !== 'PENDING'" [class.now]="a.status === 'PENDING'">
                <span class="dot"><mat-icon>hourglass_top</mat-icon></span><div><b>In review</b><span class="ur-muted">An admin checks your application</span></div></li>
              <li [class.ok]="a.status === 'APPROVED'" [class.bad]="a.status === 'REJECTED'">
                <span class="dot"><mat-icon>{{ a.status === 'REJECTED' ? 'close' : 'verified' }}</mat-icon></span>
                <div><b>{{ a.status === 'REJECTED' ? 'Not accepted' : 'Approved' }}</b>
                  <span class="ur-muted">{{ a.decidedAt ? (a.decidedAt | date: 'd MMM y') : 'You will get a notification' }}</span></div></li>
            </ol>
            <div class="tags"><span class="tag"><mat-icon>place</mat-icon>{{ a.city }}</span><span class="tag"><mat-icon>translate</mat-icon>{{ a.languages }}</span></div>
            @switch (a.status) {
              @case ('APPROVED') {
                <div class="cta"><span>Your application was approved!</span>
                  <button mat-flat-button (click)="activate()" [disabled]="busy()">Open my guide space</button></div>
              }
              @case ('REJECTED') { <p class="ur-muted">Your application was not accepted. You can send a new one below.</p> }
            }
            @if (a.adminNote) { <p class="note"><mat-icon>sticky_note_2</mat-icon><span><b>Note from the team:</b> {{ a.adminNote }}</span></p> }
          </section>
        }
        @if (!last() || last()!.status === 'REJECTED') {
          <section class="ur-card ur-pad">
            <div class="ur-card-head"><div><h2 class="ur-title">{{ last() ? 'New application' : 'Apply as a local guide' }}</h2>
              <span class="ur-muted">Tell us where you guide and why travelers will love it.</span></div></div>
            <app-guide-application-form [form]="form" />
            <div class="actions"><button mat-flat-button (click)="apply()" [disabled]="form.invalid || busy()"><mat-icon>send</mat-icon> Send application</button></div>
          </section>
        }
      }
    </div>
  `,
  styles: `
    .narrow { max-width: 860px; }
    .done { display: flex; align-items: center; gap: 18px; flex-wrap: wrap; }
    .done > * { position: relative; z-index: 1; }
    .done h2 { margin: 0 0 4px; font-size: 20px; } .done p { margin: 0; } .done div { flex: 1; }
    .big { width: 56px; height: 56px; border-radius: 18px; }
    .steps { list-style: none; margin: 4px 0 16px; padding: 0; display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; }
    .steps li { display: flex; gap: 10px; align-items: center; padding: 12px; border-radius: 14px; background: #f8f9fb; color: #98a2b3; }
    .steps li div { display: flex; flex-direction: column; } .steps b { color: #667085; font-size: 14px; }
    .dot { width: 34px; height: 34px; border-radius: 50%; display: grid; place-items: center; background: #eef0f4; flex-shrink: 0; }
    .dot mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .steps li.ok { background: #effaf3; } .ok .dot { background: #12a150; color: #fff; } .ok b { color: #0b7a3b; }
    .steps li.now { background: #fff8e6; } .now .dot { background: #e08a00; color: #fff; animation: pulse 1.8s ease infinite; } .now b { color: #b76e00; }
    .steps li.bad { background: #fff1f3; } .bad .dot { background: #e02d55; color: #fff; } .bad b { color: #c01844; }
    @keyframes pulse { 0%, 100% { box-shadow: 0 0 0 0 rgba(224, 138, 0, .35); } 50% { box-shadow: 0 0 0 8px rgba(224, 138, 0, 0); } }
    .tags { display: flex; gap: 6px; flex-wrap: wrap; }
    .tag { display: inline-flex; align-items: center; gap: 4px; padding: 4px 10px; border-radius: 999px; background: #f2f4f7; font-size: 12px; color: #475467; }
    .tag mat-icon { font-size: 15px; width: 15px; height: 15px; }
    .cta { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-top: 14px; padding: 14px 16px; border-radius: 14px; background: #effaf3; color: #0b7a3b; font-weight: 500; }
    .note { display: flex; gap: 8px; margin: 14px 0 0; padding: 12px 14px; border-radius: 12px; background: #f8f9ff; color: #344054; font-size: 14px; }
    .note mat-icon { color: #7a4cf0; font-size: 18px; width: 18px; height: 18px; }
    .actions { display: flex; justify-content: flex-end; margin-top: 8px; }
    @media (max-width: 640px) { .steps { grid-template-columns: 1fr; } }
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
  protected readonly error = signal<unknown>(null);
  protected readonly busy = signal(false);
  protected readonly tone = applicationStatusTone;
  protected readonly pretty = label;

  ngOnInit(): void {
    this.loading.set(true);
    this.error.set(null);
    this.api.mine().subscribe({
      next: (a) => {
        this.last.set(a);
        this.loading.set(false);
        // Approved while logged in: the current token has no guide role yet, get a fresh one.
        if (a?.status === 'APPROVED' && !this.auth.hasRole('guide')) this.activate();
      },
      error: (e) => { this.error.set(e); this.loading.set(false); },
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
