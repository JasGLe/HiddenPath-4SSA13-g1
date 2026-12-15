import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { UsersApi } from './users.api';
import { ReviewsApi } from './reviews.api';
import { ReportsApi } from './reports.api';
import { CurrentUserStore } from './current-user.store';
import { GuideApplicationsApi } from './guide-applications.api';
import { User } from './models';

const BASE = 'http://localhost:8888/user-reputation-service/api';

describe('user-reputation API through the gateway', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists users for the admin with only the filters that are set', () => {
    TestBed.inject(UsersApi).list({ status: 'SUSPENDED', q: '', page: 0, size: 1 }).subscribe();
    const req = http.expectOne((r) => r.url === `${BASE}/users`);
    expect(req.request.params.get('status')).toBe('SUSPENDED');
    expect(req.request.params.has('q')).toBe(false);
    expect(req.request.params.get('size')).toBe('1');
    req.flush({ content: [], page: 0, size: 1, totalElements: 2, totalPages: 2 });
  });

  it('searches reviews by author and reports by target', () => {
    TestBed.inject(ReviewsApi).search({ authorId: 'a1' }).subscribe();
    http.expectOne(`${BASE}/reviews?authorId=a1`).flush({ content: [] });
    TestBed.inject(ReportsApi).list({ targetType: 'USER', targetId: 'u1' }).subscribe();
    http.expectOne(`${BASE}/reports?targetType=USER&targetId=u1`).flush({ content: [] });
  });

  it('recomputes the trust level with PUT', () => {
    TestBed.inject(UsersApi).recomputeTrustLevel('g1').subscribe();
    const req = http.expectOne(`${BASE}/users/g1/trust-level`);
    expect(req.request.method).toBe('PUT');
    req.flush({});
  });

  it('CurrentUserStore: 404 on /me means no profile yet, suspended means blocked', async () => {
    const store = TestBed.inject(CurrentUserStore);
    const missing = store.load();
    http.expectOne(`${BASE}/users/me`).flush({ message: 'No profile' }, { status: 404, statusText: 'Not Found' });
    expect(await missing).toBe('missing');

    const blocked = store.load(true);
    http.expectOne(`${BASE}/users/me`).flush({ id: 'u1', status: 'SUSPENDED' } as User);
    expect(await blocked).toBe('blocked');
    expect(store.id()).toBe('u1');
  });
  it('guide applications: 204 on /me gives null, decision sends status + note', async () => {
    const api = TestBed.inject(GuideApplicationsApi);
    let mine: unknown = 'unset';
    api.mine().subscribe((a) => (mine = a));
    http.expectOne(`${BASE}/guide-applications/me`).flush(null, { status: 204, statusText: 'No Content' });
    expect(mine).toBeNull();

    api.decide('a1', 'APPROVED', null).subscribe();
    const req = http.expectOne(`${BASE}/guide-applications/a1`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ status: 'APPROVED', adminNote: null });
    req.flush({});
  });
});
