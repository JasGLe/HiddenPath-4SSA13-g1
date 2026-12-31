import { Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { PageHeader } from '@shared/ui/page-header';
import { ToastService } from '@shared/ui/toast.service';
import {
  CHAOS_SERVICES, ChaosMode, NotificationStats, OutboxStats, ResilienceState, Trace,
} from '../data-access/insights.models';
import { OperationsApi } from '../data-access/operations.api';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/**
 * Administrator console of experience-service and notification-service: outbox of the events,
 * circuit breakers and simulated failures, trace of one request, notification statistics.
 */
@Component({
  selector: 'app-experience-operations',
  imports: [DatePipe, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule, PageHeader],
  template: `
    <div class="ex-page">
      <app-page-header title="Technical tools" subtitle="For the IT team: messaging, resilience and tracing of the experience and notification services">
        <button mat-stroked-button type="button" (click)="refresh()"><mat-icon aria-hidden="true">refresh</mat-icon> Refresh</button>
      </app-page-header>

      <div class="ex-grid-12">
        <div class="ex-span-8 op-col">
          <section class="ex-panel ex-pad" aria-labelledby="op-outbox">
            <div class="ex-status-row">
              <h2 class="ex-section-title" id="op-outbox">Event outbox</h2>
              <button mat-stroked-button type="button" (click)="retryFailed()" [disabled]="(outbox()?.failed ?? 0) === 0">
                <mat-icon aria-hidden="true">replay</mat-icon> Retry failed
              </button>
            </div>
            <p class="ex-muted">Every event is stored with the change, then sent to RabbitMQ. A broker outage only makes "pending" grow.</p>
            @if (outbox(); as o) {
              <dl class="op-figures">
                <div [class.op-warn]="o.pending > 0"><dt>Pending</dt><dd>{{ o.pending }}</dd></div>
                <div><dt>Sent</dt><dd>{{ o.sent }}</dd></div>
                <div [class.op-bad]="o.failed > 0"><dt>Failed</dt><dd>{{ o.failed }}</dd></div>
                <div><dt>Oldest pending</dt><dd>{{ o.pending > 0 ? o.oldestPendingAgeSeconds + ' s' : 'none' }}</dd></div>
              </dl>
            } @else {
              <p class="ex-muted">Outbox statistics unavailable.</p>
            }
          </section>

          <section class="ex-panel ex-pad" aria-labelledby="op-breakers" aria-live="polite">
            <h2 class="ex-section-title" id="op-breakers">Circuit breakers</h2>
            @if (resilience(); as r) {
              <div class="op-scroll">
                <table class="op-table">
                  <thead><tr><th scope="col">Service</th><th scope="col">State</th><th scope="col">Failure rate</th><th scope="col">Calls</th><th scope="col">Short-circuited</th></tr></thead>
                  <tbody>
                    @for (b of r.circuitBreakers; track b.service) {
                      <tr>
                        <td>{{ b.service }}</td>
                        <td><span class="op-state" [class]="'op-state op-' + b.state">{{ b.state }}</span></td>
                        <td>{{ b.failureRate < 0 ? 'n/a' : b.failureRate + ' %' }}</td>
                        <td>{{ b.failedCalls }} failed / {{ b.bufferedCalls }}</td>
                        <td>{{ b.notPermittedCalls }}</td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>

              <h3 class="op-sub">Simulated failure</h3>
              @if (r.chaosEnabled) {
                <form class="op-form" [formGroup]="fault" (ngSubmit)="inject()">
                  <mat-form-field appearance="outline" class="ex-field" subscriptSizing="dynamic">
                    <mat-label>Service</mat-label>
                    <mat-select formControlName="service">
                      @for (s of services; track s) { <mat-option [value]="s">{{ s }}</mat-option> }
                    </mat-select>
                  </mat-form-field>
                  <mat-form-field appearance="outline" class="ex-field" subscriptSizing="dynamic">
                    <mat-label>Mode</mat-label>
                    <mat-select formControlName="mode">
                      <mat-option value="LATENCY">Latency</mat-option>
                      <mat-option value="FAILURE">Failure</mat-option>
                    </mat-select>
                  </mat-form-field>
                  @if (fault.controls.mode.value === 'LATENCY') {
                    <mat-form-field appearance="outline" class="ex-field" subscriptSizing="dynamic">
                      <mat-label>Latency (ms)</mat-label>
                      <input matInput type="number" formControlName="latencyMs" min="0" max="30000">
                    </mat-form-field>
                  }
                  <mat-form-field appearance="outline" class="ex-field" subscriptSizing="dynamic">
                    <mat-label>Duration (s)</mat-label>
                    <input matInput type="number" formControlName="durationSeconds" min="1" max="600">
                  </mat-form-field>
                  <button mat-flat-button type="submit" [disabled]="fault.invalid"><mat-icon aria-hidden="true">bolt</mat-icon> Inject</button>
                  <button mat-stroked-button type="button" (click)="clearFaults()" [disabled]="r.activeFaults.length === 0">Clear</button>
                </form>
                @for (f of r.activeFaults; track f.service) {
                  <p class="op-fault"><mat-icon aria-hidden="true">bolt</mat-icon>
                    {{ f.service }}: {{ f.mode === 'LATENCY' ? '+' + f.latencyMs + ' ms' : 'failure' }} until {{ f.until | date: 'mediumTime' }}</p>
                }
              } @else {
                <p class="ex-muted">Disabled: start experience-service with CHAOS_ENABLED=true (demonstration tool, off by default).</p>
              }
            } @else {
              <p class="ex-muted">Resilience state unavailable.</p>
            }
          </section>

          <section class="ex-panel ex-pad" aria-labelledby="op-trace" aria-live="polite">
            <h2 class="ex-section-title" id="op-trace">Trace of a request</h2>
            <p class="ex-muted">Paste the X-Correlation-Id header of a response to follow the request across HTTP, outbox and RabbitMQ.</p>
            <form class="op-form" [formGroup]="lookup" (ngSubmit)="findTrace()">
              <mat-form-field appearance="outline" class="ex-field op-wide" subscriptSizing="dynamic">
                <mat-label>Correlation id</mat-label>
                <input matInput formControlName="correlationId" placeholder="67aef27d-dcb0-4936-af9b-0381f50590b4" autocomplete="off">
                @if (lookup.controls.correlationId.hasError('pattern')) { <mat-error>A correlation id is a UUID.</mat-error> }
              </mat-form-field>
              <button mat-flat-button type="submit" [disabled]="lookup.invalid"><mat-icon aria-hidden="true">search</mat-icon> Find</button>
            </form>
            @if (traceMessage(); as m) { <p class="op-fault">{{ m }}</p> }
            @if (trace(); as t) {
              <p class="ex-muted op-summary">{{ t.stepCount }} step(s) in {{ t.durationMs }} ms</p>
              <ol class="op-steps">
                @for (s of t.steps; track $index) {
                  <li><span class="op-step">{{ s.step }}</span><span>{{ s.detail }}</span>
                    <small class="ex-muted">{{ s.at | date: 'HH:mm:ss.SSS' }}@if (s.actor) { , {{ s.actor }} }</small></li>
                }
              </ol>
            }
          </section>
        </div>

        <aside class="ex-side ex-span-4">
          <section class="ex-panel ex-pad" aria-labelledby="op-notifications">
            <h2 class="ex-section-title" id="op-notifications">Notifications</h2>
            @if (stats(); as s) {
              <dl class="op-figures op-figures-2">
                <div><dt>Stored</dt><dd>{{ s.total }}</dd></div>
                <div><dt>Unread</dt><dd>{{ s.unread }}</dd></div>
                <div><dt>Live connections</dt><dd>{{ s.replica.liveConnections }}</dd></div>
                <div><dt>Pushed live</dt><dd>{{ s.replica.pushedLive }}</dd></div>
              </dl>
              <p class="ex-muted op-replica">Answered by {{ s.replica.instance || 'unknown replica' }}; live figures are per replica.</p>
              <ul class="op-list">
                @for (c of s.replica.consumers; track c.name) {
                  <li><span>{{ c.name }}</span><span class="op-state" [class]="'op-state ' + (c.connected ? 'op-CLOSED' : 'op-OPEN')">{{ c.connected ? 'connected' : 'down' }}</span></li>
                }
              </ul>
              <h3 class="op-sub">By type</h3>
              <ul class="op-list">
                @for (t of s.byType; track t.type) { <li><span>{{ t.type }}</span><strong>{{ t.total }} <small class="ex-muted">({{ t.unread }} unread)</small></strong></li> }
              </ul>
            } @else {
              <p class="ex-muted">Notification statistics unavailable.</p>
            }
          </section>
        </aside>
      </div>
    </div>
  `,
  styles: `
    .op-col { display: flex; flex-direction: column; gap: 20px; }
    .op-figures { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin: 12px 0 0; }
    .op-figures-2 { grid-template-columns: repeat(2, minmax(0, 1fr)); }
    .op-figures div { padding: 12px 14px; border-radius: 14px; border: 1px solid var(--ex-border); background: var(--ex-soft); }
    .op-figures dt { font-size: 12px; color: var(--ex-muted); }
    .op-figures dd { margin: 2px 0 0; font-size: 22px; font-weight: 600; color: var(--ex-ink); }
    .op-figures .op-warn { background: var(--ex-amber-soft); border-color: transparent; }
    .op-figures .op-bad { background: var(--ex-rose-soft); border-color: transparent; }
    .op-scroll { overflow-x: auto; margin-top: 8px; }
    .op-table { width: 100%; border-collapse: collapse; font-size: 14px; }
    .op-table th { text-align: left; padding: 10px 12px; font-size: 12px; font-weight: 600; letter-spacing: 0.05em; text-transform: uppercase;
      color: var(--ex-muted); background: #fafbfc; }
    .op-table td { padding: 12px; border-top: 1px solid var(--ex-border); color: var(--ex-ink); }
    .op-state { display: inline-block; padding: 2px 10px; border-radius: 999px; font-size: 12px; font-weight: 700; background: var(--ex-slate-soft); color: var(--ex-slate-ink); }
    .op-CLOSED { background: var(--ex-green-soft); color: var(--ex-green-ink); }
    .op-OPEN, .op-FORCED_OPEN { background: var(--ex-rose-soft); color: var(--ex-rose-ink); }
    .op-HALF_OPEN { background: var(--ex-amber-soft); color: var(--ex-amber-ink); }
    .op-sub { margin: 20px 0 8px; font-size: 14px; font-weight: 600; color: var(--ex-ink); }
    .op-form { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; margin-top: 12px; }
    .op-form .mat-mdc-form-field { width: 190px; }
    .op-form .op-wide { flex: 1; min-width: 260px; }
    .op-form .mat-mdc-button-base { height: 44px; }
    .op-fault { display: flex; align-items: center; gap: 6px; margin: 12px 0 0; color: var(--ex-amber-ink); font-size: 14px; }
    .op-fault .mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .op-summary { margin: 14px 0 0; }
    .op-steps { list-style: none; margin: 8px 0 0; padding: 0 0 0 16px; border-left: 2px solid var(--ex-border); display: flex; flex-direction: column; gap: 12px; }
    .op-steps li { display: flex; flex-direction: column; gap: 2px; font-size: 14px; }
    .op-step { font-family: ui-monospace, Consolas, monospace; font-size: 12px; font-weight: 700; color: var(--ex-blue-ink); }
    .op-replica { margin: 10px 0; font-size: 13px; overflow-wrap: anywhere; }
    .op-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; font-size: 13px; }
    .op-list li { display: flex; justify-content: space-between; align-items: center; gap: 12px; overflow-wrap: anywhere; }
    @media (max-width: 640px) { .op-figures { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
  `,
})
export class OperationsPage implements OnInit {
  /** Query parameter ?correlation=<uuid>: the trace is searched as soon as the page opens. */
  readonly correlation = input<string>();

  private readonly api = inject(OperationsApi);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly services = CHAOS_SERVICES;
  readonly outbox = signal<OutboxStats | null>(null);
  readonly resilience = signal<ResilienceState | null>(null);
  readonly stats = signal<NotificationStats | null>(null);
  readonly trace = signal<Trace | null>(null);
  readonly traceMessage = signal<string | null>(null);

  readonly fault = this.fb.group({
    service: this.fb.control<string>(CHAOS_SERVICES[0], Validators.required),
    mode: this.fb.control<ChaosMode>('LATENCY', Validators.required),
    latencyMs: [5000, [Validators.required, Validators.min(0), Validators.max(30000)]],
    durationSeconds: [60, [Validators.required, Validators.min(1), Validators.max(600)]],
  });

  readonly lookup = this.fb.group({
    correlationId: ['', [Validators.required, Validators.pattern(UUID)]],
  });

  ngOnInit(): void {
    this.refresh();
    const correlation = this.correlation();
    if (correlation) {
      this.lookup.setValue({ correlationId: correlation });
      this.findTrace();
    }
  }

  refresh(): void {
    this.api.outboxStats().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (o) => this.outbox.set(o), error: () => this.outbox.set(null),
    });
    this.loadResilience();
    this.api.notificationStats().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (s) => this.stats.set(s), error: () => this.stats.set(null),
    });
  }

  private loadResilience(): void {
    this.api.resilienceState().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (r) => this.resilience.set(r), error: () => this.resilience.set(null),
    });
  }

  retryFailed(): void {
    this.api.retryFailed().pipe(takeUntilDestroyed(this.destroyRef)).subscribe((r) => {
      this.toast.success(`${r.requeued} event(s) put back in the queue`);
      this.refresh();
    });
  }

  inject(): void {
    if (this.fault.invalid) { return; }
    const v = this.fault.getRawValue();
    const request = v.mode === 'LATENCY'
      ? { service: v.service, mode: v.mode, latencyMs: v.latencyMs, durationSeconds: v.durationSeconds }
      : { service: v.service, mode: v.mode, durationSeconds: v.durationSeconds };
    this.api.injectFault(request).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      this.toast.success(`Simulated ${v.mode.toLowerCase()} on ${v.service}`);
      this.loadResilience();
    });
  }

  clearFaults(): void {
    this.api.clearFaults().pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      this.toast.success('Simulated failures removed');
      this.loadResilience();
    });
  }

  findTrace(): void {
    if (this.lookup.invalid) { return; }
    this.trace.set(null);
    this.traceMessage.set(null);
    this.api.trace(this.lookup.getRawValue().correlationId.trim()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (t) => this.trace.set(t),
      error: (e: HttpErrorResponse) => this.traceMessage.set(
        e.status === 404 ? 'No trace for this correlation id.' : 'The trace could not be read.'),
    });
  }
}
