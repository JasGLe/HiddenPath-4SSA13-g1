import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { ToastService } from '@shared/ui/toast.service';
import { Experience, ExperienceStatus } from '../data-access/models';
import { MyExperiencesPage } from './my-experiences.page';

const EXP = 'http://localhost:8888/experience-service/api/experiences';

function exp(id: string, status: ExperienceStatus): Experience {
  return {
    id, guideId: 'g1', title: 'T ' + id, description: 'd', price: 10, durationMinutes: 60, maxParticipants: 5,
    city: 'Tunis', status, categoryId: 'c1', categoryName: 'Nature', coverImageUrl: null, images: [],
    rejectionReason: status === 'REJECTED' ? 'au moins une image requise' : null,
  };
}

describe('MyExperiencesPage', () => {
  let http: HttpTestingController;
  const toast = { success: vi.fn(), error: vi.fn() };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: ToastService, useValue: toast }],
    });
    http = TestBed.inject(HttpTestingController);
  });

  function create(items: Experience[]) {
    const fixture = TestBed.createComponent(MyExperiencesPage);
    fixture.detectChanges();
    http.expectOne((r) => r.url === EXP + '/mine').flush({ content: items, totalElements: items.length, totalPages: 1, number: 0, size: 100 });
    fixture.detectChanges();
    return fixture;
  }

  it('shows "Submit for review" only for drafts and a status badge otherwise', () => {
    const fixture = create([exp('d', 'DRAFT'), exp('p', 'PENDING_REVIEW'), exp('ok', 'PUBLISHED'), exp('r', 'REJECTED'), exp('a', 'ARCHIVED')]);
    const el: HTMLElement = fixture.nativeElement;
    const submitButtons = Array.from(el.querySelectorAll('button')).filter((b) => b.textContent?.includes('Submit for review'));
    expect(submitButtons.length).toBe(1);
    // every card now shows its coloured status badge on the photo (.ex-status), drafts included
    const badges = Array.from(el.querySelectorAll('.ex-status')).map((b) => b.textContent?.trim());
    expect(badges).toEqual(['Draft', 'Pending review', 'Published', 'Rejected', 'Archived']);
    expect(el.textContent).toContain('au moins une image requise');
  });

  it('disables the button while submitting and re-enables it on refusal', () => {
    const fixture = create([exp('d', 'DRAFT')]);
    const page = fixture.componentInstance;
    page.submit(exp('d', 'DRAFT'));
    fixture.detectChanges();
    const button = (fixture.nativeElement as HTMLElement).querySelector('button[aria-busy=true]') as HTMLButtonElement;
    expect(button.disabled).toBe(true);
    http.expectOne({ method: 'POST', url: EXP + '/d/submit' }).flush({ message: 'Seule une experience en brouillon...' }, { status: 409, statusText: 'Conflict' });
    http.expectOne((r) => r.url === EXP + '/mine').flush({ content: [exp('d', 'DRAFT')], totalElements: 1, totalPages: 1, number: 0, size: 100 });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('button[aria-busy=true]')).toBeNull();
  });

  it('never calls the API for a non-draft experience', () => {
    const fixture = create([exp('p', 'PENDING_REVIEW')]);
    fixture.componentInstance.submit(exp('p', 'PENDING_REVIEW'));
    expect(http.match(EXP + '/p/submit')).toEqual([]);
  });
});
