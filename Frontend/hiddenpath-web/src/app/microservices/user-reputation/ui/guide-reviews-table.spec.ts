import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { of } from 'rxjs';
import { CurrentUserStore } from '../data-access/current-user.store';
import { ReviewsApi } from '../data-access/reviews.api';
import { GuideReviewsTable } from './guide-reviews-table';

describe('GuideReviewsTable replies', () => {
  const review = { id: 'r1', authorId: 'a', authorName: 'Ann B.', rating: 4, comment: 'Nice', createdAt: '2026-12-30T10:00:00Z', guideId: 'g' };
  const reply = vi.fn(() => of({}));

  function render(callerId: string, guideReply: string | null) {
    TestBed.configureTestingModule({ providers: [
      { provide: ReviewsApi, useValue: { search: () => of({ content: [{ ...review, guideReply }], totalElements: 1 }), reply } },
      { provide: CurrentUserStore, useValue: { id: signal(callerId) } },
    ] });
    const f = TestBed.createComponent(GuideReviewsTable);
    f.componentRef.setInput('guideId', 'g');
    f.detectChanges();
    f.detectChanges();
    return f;
  }

  it('lets the guide reply', () => {
    const f = render('g', null);
    f.nativeElement.querySelector('.answer').click();
    f.detectChanges();
    f.componentInstance['text'] = ' Thanks! ';
    f.componentInstance.send({ id: 'r1' } as never);
    expect(reply).toHaveBeenCalledWith('r1', 'Thanks!');
  });

  it('shows the reply to others without any action', () => {
    const el: HTMLElement = render('someone', 'Thanks!').nativeElement;
    expect(el.querySelector('.reply')?.textContent).toContain('Thanks!');
    expect(el.querySelector('.answer, .acts')).toBeNull();
  });
});
