import { Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ExperiencesApi } from '../data-access/experiences.api';
import { ExperienceInsightsApi } from '../data-access/insights.api';
import { PriceSuggestion, QualityScore, TimelineEntry, ValidationReport } from '../data-access/insights.models';
import { Experience } from '../data-access/models';
import { ExperienceSession } from '../data-access/session';
import { STATUS_LABEL } from '../data-access/status';
import { ExEmpty } from '../ui/ex-empty';
import { ExperienceStatusChip } from '../ui/experience-status';
import { ViolationList } from '../ui/violation-list';

/**
 * Guide workspace of one experience: quality score with advice, moderation check before
 * submitting, last moderation report, price suggestion and status history.
 */
@Component({
  selector: 'app-experience-insights',
  imports: [CurrencyPipe, DatePipe, RouterLink, MatButtonModule, MatIconModule, ExEmpty, ExperienceStatusChip, ViolationList],
  template: `
    <div class="ex-page">
      @if (loading()) {
        <div class="ex-skel-stack" role="status" aria-live="polite" aria-label="Loading the insights">
          <div class="ex-skel ex-skel-head"></div>
          <div class="ex-grid-12"><div class="ex-skel ex-skel-main ex-span-8"></div><div class="ex-skel ex-skel-side ex-span-4"></div></div>
        </div>
      } @else if (exp(); as e) {
        <a class="ex-back" [routerLink]="['/app/experiences', e.id]"><mat-icon aria-hidden="true">arrow_back</mat-icon> Back to the experience</a>
        <div class="ex-detail-head">
          <div class="ex-head-text">
            <span class="ex-kicker">Insights</span>
            <h1 class="ex-detail-title">{{ e.title }}</h1>
            <div class="ex-sub"><span><mat-icon aria-hidden="true">place</mat-icon> {{ e.city }}</span><app-experience-status [status]="e.status" /></div>
          </div>
          <div class="ex-actions">
            <a mat-stroked-button [routerLink]="['/app/experiences', e.id, 'edit']"><mat-icon aria-hidden="true">edit</mat-icon> Edit</a>
          </div>
        </div>

        <div class="ex-grid-12">
          <div class="ex-span-8 in-col">
            <section class="ex-panel ex-pad" aria-labelledby="in-quality">
              <h2 class="ex-section-title" id="in-quality">Listing quality</h2>
              @if (quality(); as q) {
                <div class="in-score">
                  <div [class]="'in-ring in-grade-' + q.grade" role="img" [attr.aria-label]="'Score ' + q.score + ' out of 100, grade ' + q.grade">
                    <strong>{{ q.score }}</strong><span>/ 100</span>
                  </div>
                  <div>
                    <p class="in-grade">Grade {{ q.grade }}</p>
                    <p class="ex-muted">{{ gradeHint(q.grade) }}</p>
                    @if (q.degraded) {
                      <p class="in-degraded" role="status"><mat-icon aria-hidden="true">cloud_off</mat-icon> Guide reputation unavailable: a neutral value was used.</p>
                    }
                  </div>
                </div>
                <ul class="in-criteria">
                  @for (c of q.criteria; track c.code) {
                    <li>
                      <div class="in-criterion"><span>{{ c.label }}</span><strong>{{ c.points }} / {{ c.max }}</strong></div>
                      <div class="in-bar" role="progressbar" [attr.aria-label]="c.label" aria-valuemin="0" [attr.aria-valuemax]="c.max" [attr.aria-valuenow]="c.points">
                        <span [style.width.%]="percent(c.points, c.max)" [class.in-bar-full]="c.points === c.max"></span>
                      </div>
                      @if (c.advice) { <p class="in-advice">{{ c.advice }}</p> }
                    </li>
                  }
                </ul>
              } @else if (qualityError()) {
                <p class="ex-muted">The score could not be computed. <button mat-button type="button" (click)="loadQuality()">Retry</button></p>
              } @else {
                <div class="ex-skel ex-skel-line"></div>
              }
            </section>

            <section class="ex-panel ex-pad" aria-labelledby="in-moderation" aria-live="polite">
              <div class="ex-status-row">
                <h2 class="ex-section-title" id="in-moderation">Moderation check</h2>
                <button mat-flat-button type="button" (click)="runPreview()" [disabled]="previewing()">
                  <mat-icon aria-hidden="true">fact_check</mat-icon> {{ previewing() ? 'Checking...' : 'Check before submitting' }}
                </button>
              </div>
              <p class="ex-muted">Runs the same rules as the automatic review, without submitting anything.</p>
              @if (report(); as r) {
                <p class="in-verdict" [class.in-verdict-ok]="r.accepted">
                  <mat-icon aria-hidden="true">{{ r.accepted ? 'check_circle' : 'cancel' }}</mat-icon>
                  {{ r.accepted ? 'Would be published' : 'Would be rejected' }}
                  <span class="ex-muted">{{ r.rulesEvaluated }} rules, {{ r.blockingCount }} blocking, {{ r.warningCount }} warning(s)
                    @if (reportSource() === 'last') { (last review, {{ r.evaluatedAt | date: 'medium' }}) }</span>
                </p>
                @if (r.violations.length > 0) { <app-violation-list [findings]="r.violations" /> }
                @else { <p class="ex-muted">Every rule passes.</p> }
              } @else {
                <p class="ex-muted">No report yet: run the check to see what the review would say.</p>
              }
            </section>
          </div>

          <aside class="ex-side ex-span-4">
            <section class="ex-panel ex-pad" aria-labelledby="in-price">
              <h2 class="ex-section-title" id="in-price">Price suggestion</h2>
              @if (price(); as p) {
                @if (p.available) {
                  <div class="ex-price-big">{{ p.suggestedPrice | currency: 'EUR' }}</div>
                  <p class="ex-muted">Between {{ p.low | currency: 'EUR' }} and {{ p.high | currency: 'EUR' }}, from {{ p.samples }} comparable
                    experience(s) in the same {{ p.scope === 'CITY' ? 'city' : 'category' }}. Your price: {{ p.currentPrice | currency: 'EUR' }}.</p>
                  <ul class="in-lines">
                    @for (l of p.lines; track l.label) { <li><span>{{ l.label }}</span><strong>{{ l.amount | currency: 'EUR' }}</strong></li> }
                  </ul>
                }
                <p class="in-explain">{{ p.explanation }}</p>
              } @else if (priceError()) {
                <p class="ex-muted">The suggestion is unavailable for now.</p>
              } @else {
                <div class="ex-skel ex-skel-line"></div>
              }
            </section>

            <section class="ex-panel ex-pad" aria-labelledby="in-history">
              <h2 class="ex-section-title" id="in-history">Status history</h2>
              @if (timeline().length > 0) {
                <ol class="in-timeline">
                  @for (t of timeline(); track t.at) {
                    <li>
                      <strong>{{ t.from ? label(t.from) + ' to ' + label(t.to) : label(t.to) }}</strong>
                      <span class="ex-muted">{{ t.at | date: 'medium' }} by {{ t.actor || 'system' }}</span>
                      @if (t.reason) { <p>{{ t.reason }}</p> }
                      @if (isAdmin && t.correlationId) {
                        <a class="in-trace" routerLink="/admin/experiences/operations" [queryParams]="{ correlation: t.correlationId }">Trace of this request</a>
                      }
                    </li>
                  }
                </ol>
              } @else {
                <p class="ex-muted">No status change recorded yet.</p>
              }
            </section>
          </aside>
        </div>
      } @else {
        <div class="ex-state">
          <app-ex-empty icon="search_off" title="Experience not found" message="This experience does not exist or you are not its owner.">
            <a mat-stroked-button routerLink="/app/experiences/mine">Back to my experiences</a>
          </app-ex-empty>
        </div>
      }
    </div>
  `,
  styles: `
    .in-col { display: flex; flex-direction: column; gap: 20px; }
    .in-score { display: flex; align-items: center; gap: 20px; margin-bottom: 18px; }
    .in-ring { width: 108px; height: 108px; border-radius: 50%; display: flex; flex-direction: column; align-items: center; justify-content: center;
      flex-shrink: 0; border: 8px solid var(--tone); background: var(--tone-soft); color: var(--ex-ink); }
    .in-ring strong { font-size: 32px; line-height: 1; }
    .in-ring span { font-size: 12px; color: var(--ex-muted); }
    .in-grade-A { --tone: var(--ex-green); --tone-soft: var(--ex-green-soft); }
    .in-grade-B { --tone: var(--ex-blue); --tone-soft: var(--ex-blue-soft); }
    .in-grade-C { --tone: var(--ex-amber); --tone-soft: var(--ex-amber-soft); }
    .in-grade-D { --tone: var(--ex-rose); --tone-soft: var(--ex-rose-soft); }
    .in-grade { margin: 0; font-size: 18px; font-weight: 600; color: var(--ex-ink); }
    .in-degraded { display: flex; align-items: center; gap: 6px; margin: 6px 0 0; color: var(--ex-amber-ink); font-size: 13px; }
    .in-degraded .mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .in-criteria { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 14px; }
    .in-criterion { display: flex; justify-content: space-between; gap: 12px; font-size: 14px; color: var(--ex-ink); }
    .in-bar { height: 8px; border-radius: 6px; background: var(--ex-soft); overflow: hidden; margin-top: 6px; }
    .in-bar span { display: block; height: 100%; border-radius: 6px; background: var(--ex-blue); transition: width 400ms var(--ex-ease); }
    .in-bar span.in-bar-full { background: var(--ex-green); }
    .in-advice { margin: 6px 0 0; font-size: 13px; color: #344054; }
    .in-verdict { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin: 12px 0; font-weight: 600; color: var(--ex-rose-ink); }
    .in-verdict.in-verdict-ok { color: var(--ex-green-ink); }
    .in-verdict .ex-muted { font-weight: 400; }
    .in-lines { list-style: none; margin: 12px 0; padding: 0; display: flex; flex-direction: column; gap: 6px; font-size: 14px; }
    .in-lines li { display: flex; justify-content: space-between; gap: 12px; }
    .in-explain { margin: 8px 0 0; font-size: 13px; color: #344054; line-height: 1.5; }
    .in-timeline { list-style: none; margin: 0; padding: 0 0 0 16px; border-left: 2px solid var(--ex-border); display: flex; flex-direction: column; gap: 14px; }
    .in-timeline li { position: relative; display: flex; flex-direction: column; gap: 2px; font-size: 14px; }
    .in-timeline li::before { content: ""; position: absolute; left: -22px; top: 5px; width: 10px; height: 10px; border-radius: 50%; background: var(--ex-blue); }
    .in-timeline p { margin: 0; color: #344054; font-size: 13px; }
    .in-trace { font-size: 13px; color: var(--ex-blue-ink); }
    @media (max-width: 640px) { .in-score { flex-direction: column; align-items: flex-start; } }
  `,
})
export class ExperienceInsightsPage implements OnInit {
  readonly id = input.required<string>();

  private readonly experiences = inject(ExperiencesApi);
  private readonly api = inject(ExperienceInsightsApi);
  private readonly destroyRef = inject(DestroyRef);

  /** An administrator can follow each status change in the Operations console. */
  protected readonly isAdmin = inject(ExperienceSession).isAdmin();
  protected readonly exp = signal<Experience | null>(null);
  protected readonly loading = signal(true);
  protected readonly quality = signal<QualityScore | null>(null);
  protected readonly qualityError = signal(false);
  protected readonly price = signal<PriceSuggestion | null>(null);
  protected readonly priceError = signal(false);
  protected readonly timeline = signal<TimelineEntry[]>([]);
  protected readonly report = signal<ValidationReport | null>(null);
  /** 'last' = report stored by the automatic review, 'preview' = check just run by the guide. */
  protected readonly reportSource = signal<'last' | 'preview'>('last');
  protected readonly previewing = signal(false);

  ngOnInit(): void {
    this.experiences.get(this.id()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (e) => {
        this.exp.set(e);
        this.loading.set(false);
        this.loadQuality();
        this.loadPrice();
        this.loadTimeline();
        this.loadLastReport();
      },
      error: () => this.loading.set(false),
    });
  }

  protected loadQuality(): void {
    this.qualityError.set(false);
    this.api.qualityScore(this.id()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (q) => this.quality.set(q),
      error: () => this.qualityError.set(true),
    });
  }

  private loadPrice(): void {
    this.api.priceSuggestion(this.id()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (p) => this.price.set(p),
      error: () => this.priceError.set(true),
    });
  }

  private loadTimeline(): void {
    this.api.timeline(this.id()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (entries) => this.timeline.set(entries),
      error: () => this.timeline.set([]),
    });
  }

  /** 404 = never reviewed: the panel simply invites the guide to run the check. */
  private loadLastReport(): void {
    this.api.validationReport(this.id()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (r) => { this.report.set(r); this.reportSource.set('last'); },
      error: () => this.report.set(null),
    });
  }

  runPreview(): void {
    if (this.previewing()) { return; }
    this.previewing.set(true);
    this.api.validatePreview(this.id()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (r) => { this.report.set(r); this.reportSource.set('preview'); this.previewing.set(false); },
      error: () => this.previewing.set(false),
    });
  }

  protected label(status: keyof typeof STATUS_LABEL): string {
    return STATUS_LABEL[status] ?? status;
  }

  protected percent(points: number, max: number): number {
    return max > 0 ? Math.round((points / max) * 100) : 0;
  }

  protected gradeHint(grade: QualityScore['grade']): string {
    switch (grade) {
      case 'A': return 'Excellent listing: travelers have everything they need.';
      case 'B': return 'Good listing: a few details would make it stand out.';
      case 'C': return 'Average listing: follow the advice below to gain points.';
      default: return 'Incomplete listing: it is likely to be rejected or ignored.';
    }
  }
}
