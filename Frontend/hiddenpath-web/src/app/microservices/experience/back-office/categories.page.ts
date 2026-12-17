import { Component, inject, OnInit, signal } from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { ConfirmService } from '@shared/ui/confirm-dialog';
import { EmptyState } from '@shared/ui/empty-state';
import { PageHeader } from '@shared/ui/page-header';
import { ToastService } from '@shared/ui/toast.service';
import { CategoriesApi } from '../data-access/categories.api';
import { Category } from '../data-access/models';

/** CRUD on /api/categories. */
@Component({
  selector: 'app-admin-categories',
  // FormsModule provides NgForm on the bare <form>: without it (ngSubmit) never fires and
  // clicking Add does a native submit that reloads the page.
  imports: [FormsModule, ReactiveFormsModule, MatCardModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatProgressSpinnerModule, PageHeader, EmptyState],
  template: `
    <div class="page">
      <app-page-header title="Categories" subtitle="Categories available for experiences" />
      <form class="add" (ngSubmit)="save()">
        <mat-form-field>
          <mat-label>{{ editing() ? 'Rename category' : 'New category' }}</mat-label>
          <input matInput [formControl]="name" maxlength="100" />
        </mat-form-field>
        <button mat-flat-button type="submit" [disabled]="name.invalid">{{ editing() ? 'Save' : 'Add' }}</button>
        @if (editing()) { <button mat-button type="button" (click)="cancel()">Cancel</button> }
      </form>
      @if (loading()) { <mat-spinner diameter="40" /> }
      @else if (items().length === 0) { <app-empty-state icon="category" message="No category yet." /> }
      @else {
        <div class="list">
          @for (c of items(); track c.id) {
            <mat-card class="row">
              <span>{{ c.name }}</span>
              <span class="spacer"></span>
              <button mat-icon-button aria-label="Rename" (click)="edit(c)"><mat-icon>edit</mat-icon></button>
              <button mat-icon-button aria-label="Delete" (click)="remove(c)"><mat-icon>delete</mat-icon></button>
            </mat-card>
          }
        </div>
      }
    </div>
  `,
  styles: `
    .add { display: flex; gap: 12px; align-items: center; margin-top: 16px; }
    .list { display: flex; flex-direction: column; gap: 8px; max-width: 520px; }
    .row { display: flex; flex-direction: row; align-items: center; padding: 4px 8px 4px 16px; }
    .spacer { flex: 1; }
  `,
})
export class AdminCategoriesPage implements OnInit {
  private readonly api = inject(CategoriesApi);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);

  protected readonly items = signal<Category[]>([]);
  protected readonly loading = signal(true);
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