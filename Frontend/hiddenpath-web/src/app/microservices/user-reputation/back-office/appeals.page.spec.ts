import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ToastService } from '@shared/ui/toast.service';
import { AppealsApi } from '../data-access/appeals.api';
import { AppealsPage } from './appeals.page';

describe('AppealsPage', () => {
  it('accepts without a note, but needs one to reject', () => {
    const decide = vi.fn(() => of({}));
    const row = { id: 'x', userId: 'u', userName: 'Lina T', userEmail: 'l@h.p', message: 'Not me', status: 'PENDING', adminNote: null, createdAt: '2026-12-30T10:00:00Z' };
    TestBed.configureTestingModule({ providers: [
      provideRouter([]),
      { provide: ToastService, useValue: { success: vi.fn() } },
      { provide: AppealsApi, useValue: { list: () => of({ content: [row], totalElements: 1 }), decide } },
    ] });
    const f = TestBed.createComponent(AppealsPage);
    f.detectChanges();
    expect(f.nativeElement.textContent).toContain('Not me');
    expect(f.nativeElement.querySelector('.reject').disabled).toBe(true);
    f.nativeElement.querySelector('.accept').click();
    expect(decide).toHaveBeenCalledWith('x', 'ACCEPTED', null);
  });
});
