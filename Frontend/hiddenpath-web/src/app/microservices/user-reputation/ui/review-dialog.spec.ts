import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { of } from 'rxjs';
import { ReviewsApi } from '../data-access/reviews.api';
import { ReviewDialog } from './review-dialog';

describe('ReviewDialog detailed ratings', () => {
  it('sends the ones given, null for the others, and a second click clears', () => {
    const create = vi.fn((_: unknown) => of({}));
    TestBed.configureTestingModule({ providers: [
      { provide: MAT_DIALOG_DATA, useValue: { experienceId: 'e', guideId: 'g', title: 'T', city: 'Tunis', bookingDate: '2026-12-01' } },
      { provide: MatDialogRef, useValue: { close: vi.fn() } },
      { provide: ReviewsApi, useValue: { create } },
    ] });
    const f = TestBed.createComponent(ReviewDialog);
    f.detectChanges();
    const star = (label: string, n: number) =>
      f.nativeElement.querySelectorAll(`app-star-input[aria-label="${label}"] button`)[n - 1].click();
    star('Communication', 4);
    star('Safety', 3);
    f.detectChanges();
    star('Safety', 3);
    f.componentInstance.publish();
    expect(create).toHaveBeenCalledWith(expect.objectContaining({
      rating: 5, communicationRating: 4, safetyRating: null, authenticityRating: null,
    }));
  });
});
