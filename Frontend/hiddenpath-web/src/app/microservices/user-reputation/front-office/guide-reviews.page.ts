import { Component, inject } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { PageHeader } from '@shared/ui/page-header';
import { CurrentUserStore } from '../data-access/current-user.store';
import { GuideReviewsTable } from '../ui/guide-reviews-table';

@Component({
  selector: 'app-guide-reviews',
  imports: [MatCardModule, PageHeader, GuideReviewsTable],
  template: `
    <div class="page">
      <app-page-header title="Reviews about me" subtitle="Report a review that breaks the rules; an admin will check it" />
      <mat-card><app-guide-reviews-table [guideId]="store.id()!" /></mat-card>
    </div>
  `,
})
export class GuideReviewsPage {
  protected readonly store = inject(CurrentUserStore);
}
