import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { FormBuilder } from '@angular/forms';
import { provideRouter, Router } from '@angular/router';
import { ToastService } from '@shared/ui/toast.service';
import { ExperienceFormPage } from './experience-form.page';
import { ExperiencesListPage, priceRangeValidator } from './experiences-list.page';
import { NotificationsPage } from './notifications.page';

const EXP = 'http://localhost:8888/experience-service/api';
const NOTIF = 'http://localhost:8888/notification-service/api/notifications';

describe('experience pages', () => {
  let http: HttpTestingController;
  const toast = { success: vi.fn(), error: vi.fn() };

  beforeEach(() => {
    toast.success.mockReset();
    toast.error.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ToastService, useValue: toast },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  describe('ExperienceFormPage', () => {
    function create() {
      const fixture = TestBed.createComponent(ExperienceFormPage);
      fixture.detectChanges();
      http.expectOne(`${EXP}/categories`).flush([{ id: 'c1', name: 'Nature' }]);
      return fixture;
    }

    function fillValid(page: ExperienceFormPage) {
      page.form.setValue({
        title: 'Kayak a Tabarka', description: 'Une sortie kayak le long de la cote corallienne.',
        city: 'Tabarka', categoryId: 'c1', price: 45, durationMinutes: 120, maxParticipants: 8,
      });
      (page as unknown as { photo: File }).photo = new File(['x'], 'kayak.jpg', { type: 'image/jpeg' });
      page.resize = () => Promise.resolve(new File(['jpeg'], 'kayak.jpg', { type: 'image/jpeg' }));
    }

    it('applies the backend rules (title >= 5, description >= 30, price > 0)', () => {
      const page = create().componentInstance;
      page.form.patchValue({ title: 'abc', description: 'trop court', price: 0, durationMinutes: 0, maxParticipants: 0 });
      expect(page.form.controls.title.hasError('minlength')).toBe(true);
      expect(page.form.controls.description.hasError('minlength')).toBe(true);
      expect(page.form.controls.price.hasError('min')).toBe(true);
      expect(page.form.controls.durationMinutes.hasError('min')).toBe(true);
      expect(page.form.controls.categoryId.hasError('required')).toBe(true);
      fillValid(page);
      expect(page.form.valid).toBe(true);
    });

    it('shows a mat-error per invalid field once touched', () => {
      const fixture = create();
      fixture.componentInstance.form.patchValue({ title: 'abc' });
      fixture.componentInstance.form.markAllAsTouched();
      fixture.detectChanges();
      const errors = fixture.nativeElement.querySelectorAll('mat-error');
      expect(errors.length).toBeGreaterThan(3);
      expect(fixture.nativeElement.textContent).toContain('At least 5 characters');
    });

    it('sends no guideId, uploads the chosen photo as cover and resets saving', async () => {
      const fixture = create();
      const page = fixture.componentInstance;
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      fillValid(page);
      page.submit();
      const req = http.expectOne(`${EXP}/experiences`);
      expect(req.request.body.guideId).toBeUndefined();
      expect(req.request.body.title).toBe('Kayak a Tabarka');
      req.flush({ id: 'e1' });
      await Promise.resolve();
      const photo = http.expectOne((r) => r.method === 'POST' && r.url === `${EXP}/experiences/e1/images/upload`);
      expect(photo.request.body).toBeInstanceOf(FormData);
      expect((photo.request.body as FormData).get('file')).toBeInstanceOf(File);
      expect(photo.request.params.get('cover')).toBe('true');
      photo.flush({ id: 'i1', url: 'data:image/jpeg;base64,AAAA', cover: true, experienceId: 'e1' });
      expect(navigate).toHaveBeenCalledWith(['/app/experiences', 'e1']);
      expect((page as unknown as { saving: () => boolean }).saving()).toBe(false);
    });

    it('resets saving on error and keeps the server field errors', () => {
      const page = create().componentInstance;
      fillValid(page);
      page.submit();
      http.expectOne(`${EXP}/experiences`).flush(
        { status: 400, details: { title: 'Le titre doit contenir entre 5 et 255 caracteres.' } },
        { status: 400, statusText: 'Bad Request' });
      expect((page as unknown as { saving: () => boolean }).saving()).toBe(false);
      expect((page as unknown as { serverErrors: () => Record<string, string> }).serverErrors()['title']).toContain('5');
    });

    it('requires a photo on creation', () => {
      const fixture = create();
      const page = fixture.componentInstance;
      fillValid(page);
      (page as unknown as { photo: File | null }).photo = null;
      page.submit();
      http.expectNone(`/experiences`);
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('Add a photo');
      expect(fixture.nativeElement.textContent).toContain('Choose a photo');
    });

    it('does not call the API when the form is invalid', () => {
      const page = create().componentInstance;
      page.submit();
      http.expectNone(`${EXP}/experiences`);
    });
  });

  describe('ExperiencesListPage', () => {
    it('rejects minPrice > maxPrice', () => {
      const group = new FormBuilder().group({ minPrice: 100, maxPrice: 20 });
      expect(priceRangeValidator(group)).toEqual({ priceRange: true });
      group.patchValue({ maxPrice: 200 });
      expect(priceRangeValidator(group)).toBeNull();
    });

    it('asks for PUBLISHED only, shows the error state and retries', () => {
      const fixture = TestBed.createComponent(ExperiencesListPage);
      fixture.detectChanges();
      http.expectOne(`${EXP}/categories`).flush([]);
      const first = http.expectOne((r) => r.url === `${EXP}/experiences`);
      expect(first.request.params.get('status')).toBe('PUBLISHED');
      expect(first.request.params.get('sort')).toBe('title,asc');
      first.flush({ message: 'down' }, { status: 503, statusText: 'Unavailable' });
      fixture.detectChanges();
      expect(fixture.componentInstance.state()).toBe('error');
      const retry: HTMLButtonElement = Array.from<HTMLButtonElement>(fixture.nativeElement.querySelectorAll('button'))
        .find((b) => b.textContent?.includes('Retry'))!;
      retry.click();
      http.expectOne((r) => r.url === `${EXP}/experiences`)
        .flush({ content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 });
      fixture.detectChanges();
      expect(fixture.componentInstance.state()).toBe('ready');
      expect(fixture.nativeElement.textContent).toContain('No experience matches');
    });
  });

  describe('NotificationsPage', () => {
    it('loads my notifications and the unread counter, then marks one as read', () => {
      const fixture = TestBed.createComponent(NotificationsPage);
      fixture.detectChanges();
      http.expectOne((r) => r.url === `${NOTIF}/mine`).flush({
        items: [{ id: 'n1', userId: 'u', type: 'EXPERIENCE_PUBLISHED', title: 'Experience publiee', message: 'ok', isRead: false, createdAt: '2026-12-25T10:00:00Z' }],
        page: 0, size: 10, total: 1, totalPages: 1,
      });
      http.expectOne(`${NOTIF}/unread-count`).flush({ count: 1 });
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('1 unread');

      const page = fixture.componentInstance;
      page.markRead(page.items()[0]);
      http.expectOne({ method: 'PATCH', url: `${NOTIF}/n1/read` }).flush({});
      expect(page.unread()).toBe(0);
      expect(page.items()[0].isRead).toBe(true);
    });
  });
});
