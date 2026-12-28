import { Component, inject, OnInit, signal } from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { ExEmpty } from '../ui/ex-empty';
import { PageHeader } from '@shared/ui/page-header';
import { ToastService } from '@shared/ui/toast.service';
import { CategoriesApi } from '../data-access/categories.api';
import { Category } from '../data-access/models';

/** CRUD on /api/categories. */
@Component({
  selector: 'app-admin-categories',
  // FormsModule provides NgForm on the bare <form>: without it (ngSubmit) never fires and
  // clicking Add does a native submit that reloads the page.
  imports: [FormsModule, ReactiveFormsModule, MatCardModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatProgressSpinnerModule, PageHeader, ExEmpty],
  template: `
    <div class="ex-page">
      <app-page-header title="Categories" [subtitle]="loading() ? 'Loading...' : items().length + ' categor' + (items().length === 1 ? 'y' : 'ies') + ' available for experiences'" />
      <form class="ex-card-plain ex-pad add" (ngSubmit)="save()" [attr.aria-label]="editing() ? 'Rename category' : 'Add a category'">
        <mat-form-field appearance="outline" class="ex-field add-field" subscriptSizing="dynamic">
          <mat-label>{{ editing() ? 'Rename category' : 'New category' }}</mat-label>
          <mat-icon matPrefix aria-hidden="true">{{ editing() ? 'edit' : 'category' }}</mat-icon>
          <input matInput [formControl]="name" maxlength="100" />
          <mat-hint align="end">{{ name.value.length }}/100</mat-hint>
        </mat-form-field>
        <button mat-flat-button type="submit" [disabled]="name.invalid">
          <mat-icon aria-hidden="true">{{ editing() ? 'save' : 'add' }}</mat-icon> {{ editing() ? 'Save' : 'Add' }}
        </button>
        @if (editing()) { <button mat-button type="button" (click)="cancel()">Cancel</button> }
      </form>
      @if (loading()) {
        <div class="ex-skel-stack list" role="status" aria-label="Loading categories">@for (s of skeletons; track s) { <div class="ex-skel ex-skel-line"></div> }</div>
      } @else if (items().length === 0) {
        <div class="ex-state"><app-ex-empty icon="category" title="No category yet" message="Add the first category: guides choose one for each experience." /></div>
      } @else {
        <ul class="list ex-stagger" aria-label="Categories">
          @for (c of items(); track c.id) {
            <li class="ex-card-plain ex-lift row" [class.row-editing]="editing()?.id === c.id">
              <div class="ex-icon-tile ex-tone ex-tone-green"><mat-icon aria-hidden="true">sell</mat-icon></div>
              <span class="name">{{ c.name }}</span>
              <button mat-icon-button type="button" [attr.aria-label]="'Rename ' + c.name" (click)="edit(c)"><mat-icon>edit</mat-icon></button>
              <button mat-icon-button type="button" class="ex-danger" [attr.aria-label]="'Delete ' + c.name" (click)="remove(c)"><mat-icon>delete_outline</mat-icon></button>
            </li>
          }
        </ul>
      }
    </div>
  `,
  styles: `
    .add { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; max-width: 640px; box-sizing: border-box; }
    .add-field { flex: 1 1 260px; }
    .add .mat-mdc-button-base { height: 44px; }
    .list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; max-width: 640px; }
    .row { display: flex; align-items: center; gap: 12px; padding: 10px 10px 10px 14px; }
    .row-editing { border-color: var(--ex-blue); box-shadow: 0 0 0 2px var(--ex-blue-soft); }
    .name { flex: 1; min-width: 0; font-weight: 600; color: var(--ex-ink); overflow-wrap: anywhere; }
  `,
})
export class AdminCategoriesPage implements OnInit {
  private readonly api = inject(CategoriesApi);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);

  protected readonly items = signal<Category[]>([]);
  protected readonly loading = signal(true);
  protected readonly skeletons = [1, 2, 3];
  protected readonly editing = signal<Category | null>(null);
  protected readonly name = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(100)] });

  ngOnInit(): void { this.reload(); }

  private reload(): void {
    this.api.list().subscribe({
      next: (c) => { this.items.set(c); this.loading.set(false); },
      error: () => this.loading.set(false),
    });
  }

  protected edit(c: Category): void { this.editing.set(c); this.name.setValue(c.name); }

  protected cancel(): void { this.editing.set(null); this.name.reset(''); }

  protected save(): void {
    const value = this.name.value.trim();
    if (!value) return;
    const current = this.editing();
    (current ? this.api.update(current.id, value) : this.api.create(value)).subscribe(() => {
      this.toast.success(current ? 'Category renamed' : 'Category added');
      this.cancel();
      this.reload();
    });
  }

  protected async remove(c: Category): Promise<void> {
    const ok = await this.confirm.ask({ title: 'Delete category', message: `Delete "${c.name}"?`, confirmLabel: 'Delete', danger: true });
    if (!ok) return;
    this.api.delete(c.id).subscribe(() => { this.toast.success('Category deleted'); this.reload(); });
  }
}