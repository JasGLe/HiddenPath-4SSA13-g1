import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe, formatDate } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { FormBuilder } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '@core/auth/auth.service';
import { Unavailable } from '@shared/ui/unavailable';
import { ToastService } from '@shared/ui/toast.service';
import { GuideApplicationsApi } from '../data-access/guide-applications.api';
import { GuideApplication } from '../data-access/models';
import { guideApplicationForm } from '../data-access/guide-application.form';
import { GuideApplicationForm } from '../ui/guide-application-form';
import { Trail, TrailStop } from '../ui/trail';

type State = 'none' | 'PENDING' | 'REJECTED' | 'APPROVED' | 'guide';

const HEADER: Record<State, { title: string; lead: string }> = {
  none: { title: 'Become a guide', lead: 'You know places no guidebook mentions. Take travelers there.' },
  PENDING: { title: 'Your application is being reviewed', lead: 'You will get a notification when it is decided. You can use HiddenPath as usual until then.' },
  REJECTED: { title: 'Your application was not accepted', lead: 'You can change it and send it again below.' },
  APPROVED: { title: 'Your application was approved', lead: 'Open your guide space to publish your first experience.' },
  guide: { title: 'You are a guide', lead: 'Your guide space is open and travelers can find you.' },
};

/** Apply to become a guide, follow the application, and switch to the guide space once approved. */
@Component({
  selector: 'app-become-guide',
  imports: [DatePipe, RouterLink, MatButtonModule, MatIconModule, GuideApplicationForm, Trail, Unavailable],
  template: `
    <div class="home">
      @if (loading()) { <div class="ur-skel" style="height: 300px"></div> }
      @else if (error() && state() !== 'guide') {
        <section class="map"><h1>Become a guide</h1></section>
        <div class="area"><app-unavailable title="Your guide application is unavailable" service="reputation" [error]="error()" (retry)="ngOnInit()" /></div>
      } @else {
        <section class="map">
          <h1>{{ header().title }}</h1>
          <p class="lead">{{ header().lead }}</p>
          @if (state() === 'APPROVED') { <button mat-flat-button class="open" (click)="activate()" [disabled]="busy()">Open my guide space</button> }
          @if (state() === 'guide') { <button mat-flat-button class="open" (click)="goGuide()">Open my guide space</button> }
          <app-trail [stops]="stops()" />
        </section>

        <div class="cols">
          <div class="main">
            @if (last(); as a) {
              @if (a.adminNote && state() !== 'guide') {
                <section class="area note" [class.bad]="a.status === 'REJECTED'"><h2>Note from the team</h2><p>{{ a.adminNote }}</p></section>
              }
              @if (state() === 'PENDING' || state() === 'APPROVED') {
                <section class="area">
                  <h2>What you sent</h2>
                  <dl>
                    <div><dt>City</dt><dd>{{ a.city }}</dd></div>
                    <div><dt>Languages</dt><dd>{{ a.languages }}</dd></div>
                    <div><dt>Sent</dt><dd>{{ a.createdAt | date: 'd MMM y, HH:mm' }}</dd></div>
                    <div class="wide"><dt>Why you want to guide</dt><dd>{{ a.motivation }}</dd></div>
                  </dl>
                </section>
              }
            }
            @if (state() === 'none' || state() === 'REJECTED') {
              <form class="area" (submit)="$event.preventDefault(); apply()">
                <h2>{{ state() === 'REJECTED' ? 'Send it again' : 'Your application' }}</h2>
                <p class="hint">{{ state() === 'REJECTED' ? 'We kept what you wrote last time.' : 'Three answers, read by a person on our team.' }}</p>
                <app-guide-application-form [form]="form" />
                <div class="actions"><button mat-flat-button type="submit" [disabled]="form.invalid || busy()">{{ busy() ? 'Sending' : 'Send application' }}</button></div>
              </form>
            }
            @if (state() === 'guide') {
              <section class="area">
                <h2>Where to go next</h2>
                <ul>
                  <li><a routerLink="/app/experiences/new"><mat-icon aria-hidden="true">add_location_alt</mat-icon><span><b>Create an experience</b><span>Describe the place, the price and the group</span></span></a></li>
                  <li><a routerLink="/app/experiences/mine"><mat-icon aria-hidden="true">tour</mat-icon><span><b>My experiences</b><span>Edit what you already offer</span></span></a></li>
                  <li><a routerLink="/app/account/guide/reviews"><mat-icon aria-hidden="true">reviews</mat-icon><span><b>Reviews about me</b><span>Read them and answer</span></span></a></li>
                </ul>
              </section>
            }
          </div>

          <section class="area" aria-labelledby="can">
            <h2 id="can">What guides do here</h2>
            <ul class="facts">
              <li><mat-icon aria-hidden="true">map</mat-icon><span><b>Publish experiences</b><span>You choose the place, the price and the size of the group.</span></span></li>
              <li><mat-icon aria-hidden="true">forum</mat-icon><span><b>Answer reviews</b><span>Travelers rate the day, and your reply shows under their review.</span></span></li>
              <li><mat-icon aria-hidden="true">workspace_premium</mat-icon><span><b>Earn trust</b><span>Good reviews raise your level from Newcomer to Platinum.</span></span></li>
            </ul>
          </section>
        </div>
      }
    </div>
  `,
  styleUrls: ['../../../core/pages/home/home.scss'],
  styles: `
    .lead { max-width: 60ch; } app-trail { margin-top: 28px; } .open { margin-top: 18px; }
    .cols { display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 3fr); gap: 20px; align-items: start; }
    .main { display: flex; flex-direction: column; gap: 20px; min-width: 0; }
    .hint { margin: 4px 0 18px; color: #475467; } .actions { display: flex; justify-content: flex-end; margin-top: 20px; }
    .note p { margin: 8px 0 0; line-height: 1.55; color: #344054; white-space: pre-line; overflow-wrap: anywhere; } .note.bad { border-color: #e9b9b5; background: #fff8f7; }
    dl { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 18px; margin: 16px 0 0; } .wide { grid-column: 1 / -1; }
    dt { font-size: 14px; color: #475467; } dd { margin: 3px 0 0; line-height: 1.55; color: #101828; white-space: pre-line; overflow-wrap: anywhere; }
    ul { list-style: none; margin: 8px 0 0; padding: 0; }
    li a, .facts li { display: flex; gap: 14px; padding: 12px; margin: 0 -12px; border-radius: 12px; color: #101828; text-decoration: none; }
    li a:hover { background: #eef3ff; } li mat-icon { flex: none; color: #2f6bff; }
    li b, li span span { display: block; } li b { font-weight: 600; } li span span { margin-top: 2px; font-size: 14px; line-height: 1.5; color: #475467; }
    @media (max-width: 1100px) { .cols { grid-template-columns: minmax(0, 1fr); } }
    @media (max-width: 600px) { dl { grid-template-columns: minmax(0, 1fr); } .actions button { flex: 1; } }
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

  protected readonly state = computed<State>(() => this.auth.hasRole('guide') ? 'guide' : this.last()?.status ?? 'none');
  protected readonly header = computed(() => HEADER[this.state()]);

  protected readonly stops = computed<TrailStop[]>(() => {
    const s = this.state(), a = this.last();
    const day = (d: string | null | undefined, text: string) => d ? formatDate(d, 'd MMM y', 'en-US') : text;
    const accepted = s === 'guide' || s === 'APPROVED';
    return [
      { label: 'Apply', icon: 'edit', ...(s === 'none' ? { state: 'now', text: 'Tell us about you' } : { state: 'done', text: day(a?.createdAt, 'Sent') }) },
      { label: 'Review', icon: s === 'REJECTED' ? 'close' : 'hourglass_top',
        ...(accepted ? { state: 'done', text: 'Accepted' } : s === 'REJECTED' ? { state: 'bad', text: 'Not accepted' }
          : s === 'PENDING' ? { state: 'now', text: 'In progress' } : { state: 'todo', text: 'Our team reads it' }) },
      { label: 'Guide space', icon: 'hiking',
        ...(s === 'guide' ? { state: 'done', text: 'Open' } : s === 'APPROVED' ? { state: 'now', text: 'Ready to open' } : { state: 'todo', text: 'Publish experiences' }) },
    ] as TrailStop[];
  });

  ngOnInit(): void {
    this.loading.set(true);
    this.error.set(null);
    this.api.mine().subscribe({
      next: (a) => {
        this.last.set(a);
        this.loading.set(false);
        if (a?.status === 'REJECTED') this.form.reset({ city: a.city, languages: a.languages, motivation: a.motivation });
        // Approved while logged in: the current token has no guide role yet, get a fresh one.
        if (a?.status === 'APPROVED' && !this.auth.hasRole('guide')) this.activate();
      },
      error: (e) => { this.error.set(e); this.loading.set(false); },
    });
  }

  apply(): void {
    if (this.form.invalid || this.busy()) return;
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
