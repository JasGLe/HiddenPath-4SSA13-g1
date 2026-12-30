import { Component, inject } from '@angular/core';
import { PageHeader } from '@shared/ui/page-header';
import { CurrentUserStore } from '../data-access/current-user.store';
import { GuideReviewsTable } from '../ui/guide-reviews-table';

@Component({
  selector: 'app-guide-reviews',
  imports: [PageHeader, GuideReviewsTable],
  template: `
    <div class="ur-page">
      <app-page-header title="Reviews about me" subtitle="Reply publicly, or report a review that breaks the rules; an admin will check it" />
      <section class="ur-card ur-pad"><app-guide-reviews-table [guideId]="store.id()!" /></section>
    </div>
  `,
})
export class GuideReviewsPage {
  protected readonly store = inject(CurrentUserStore);
}
