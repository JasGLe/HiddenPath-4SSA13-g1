import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { AuthService } from '@core/auth/auth.service';
import { StatusChip } from '@shared/ui/status-chip';
import { Unavailable } from '@shared/ui/unavailable';
import { ToastService } from '@shared/ui/toast.service';
import { AppealsApi } from '../data-access/appeals.api';
import { CurrentUserStore } from '../data-access/current-user.store';
import { applicationStatusTone, label } from '../data-access/levels';
import { Appeal } from '../data-access/models';

/** Where suspended and banned users land; a suspended user can appeal from here. */
@Component({
  selector: 'app-account-blocked',
  imports: [DatePipe, FormsModule, MatIconModule, MatButtonModule, MatFormFieldModule, MatInputModule, StatusChip, Unavailable],
  template: `
    @if (error()) {
      <div class="ur-card"><app-unavailable title="Account status unavailable" service="reputation" [error]="error()" (retry)="ngOnInit()" /></div>
    } @else if (checked()) {
    <div class="ur-card card">
      <span class="ur-icon-tile big" [class]="status() === 'banned' ? 'ur-tone-rose' : 'ur-tone-amber'">
        <mat-icon>{{ status() === 'banned' ? 'block' : 'pause_circle' }}</mat-icon></span>
      <h1>Your account is {{ status() }}</h1>
      <p>{{ status() === 'banned' ? 'Your account was banned by a moderator. Contact support if you think this is a mistake.'
                                  : 'You cannot post anything while your account is suspended. If you think this is a mistake, you can appeal.' }}</p>
      @if (status() === 'suspended' && loaded()) {
        @if (appeal(); as a) {
          <div class="appeal">
            <div class="row"><b>Your appeal of {{ a.createdAt | date: 'd MMM y' }}</b>
              <app-status-chip [value]="a.status" [label]="pretty(a.status)" [tone]="tone(a.status)" /></div>
            <span class="msg">{{ a.message }}</span>
            @if (a.adminNote) { <span><b>Note from the team:</b> {{ a.adminNote }}</span> }
          </div>
        }
        @if (appeal()?.status !== 'PENDING') {
          <mat-form-field appearance="outline" class="wide">
            <mat-label>Why is it a mistake?</mat-label>
            <textarea matInput rows="4" maxlength="2000" [(ngModel)]="message"></textarea>
          </mat-form-field>
          <button mat-flat-button class="send" (click)="send()" [disabled]="busy() || !message.trim()"><mat-icon>send</mat-icon> Send my appeal</button>
        }
      }
      <button mat-stroked-button (click)="auth.logout()"><mat-icon>logout</mat-icon> Log out</button>
    </div>
    }
  `,
  styles: `
    :host { display: flex; justify-content: center; padding-top: 48px; }
    .card { max-width: 480px; padding: 36px 32px; text-align: center; display: flex; flex-direction: column; align-items: center; gap: 10px; }
    .big { width: 64px; height: 64px; border-radius: 20px; } .big mat-icon { font-size: 32px; width: 32px; height: 32px; }
    h1 { margin: 8px 0 0; font-size: 22px; } p { margin: 0 0 8px; color: #475467; line-height: 1.55; }
    .wide { width: 100%; }
    .appeal { width: 100%; box-sizing: border-box; padding: 12px 14px; border-radius: 12px; background: #f8f9ff; color: #344054; font-size: 14px;
      text-align: left; display: flex; flex-direction: column; gap: 6px; margin-bottom: 8px; }
    .row { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
    .msg { white-space: pre-line; overflow-wrap: anywhere; }
  `,
})
export class AccountBlockedPage implements OnInit {
  protected readonly auth = inject(AuthService);
  private readonly store = inject(CurrentUserStore);
  private readonly api = inject(AppealsApi);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  protected readonly status = computed(() => (this.store.user()?.status ?? 'SUSPENDED').toLowerCase());
  protected readonly appeal = signal<Appeal | null>(null);
  protected readonly loaded = signal(false);
  protected readonly checked = signal(false);
  protected readonly error = signal<unknown>(null);
  protected readonly busy = signal(false);
  protected readonly tone = applicationStatusTone;
  protected readonly pretty = label;
  protected message = '';

  async ngOnInit(): Promise<void> {
    // the appeal may have been accepted since: look at the account again before saying it is blocked
    try {
      const state = await this.store.load(true);
      if (state !== 'blocked') { this.router.navigateByUrl('/app/account/profile'); return; }
    } catch (e) {
      this.error.set(e);
      return;
    }
    this.error.set(null);
    this.checked.set(true);
    this.api.mine().subscribe({ next: (a) => { this.appeal.set(a); this.loaded.set(true); }, error: (e) => this.error.set(e) });
  }

  send(): void {
    this.busy.set(true);
    this.api.submit(this.message.trim()).subscribe({
      next: (a) => { this.appeal.set(a); this.message = ''; this.busy.set(false); this.toast.success('Appeal sent'); },
      error: () => this.busy.set(false),
    });
  }
}
