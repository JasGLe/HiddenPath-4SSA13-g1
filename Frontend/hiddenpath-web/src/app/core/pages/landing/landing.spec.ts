import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { signal } from '@angular/core';
import { WelcomePage } from './landing';
import { AuthService } from '@core/auth/auth.service';

describe('Landing page', () => {
  let loginSpy: ReturnType<typeof vi.fn>;
  let registerSpy: ReturnType<typeof vi.fn>;

  beforeEach(async () => {
    loginSpy = vi.fn();
    registerSpy = vi.fn();

    await TestBed.configureTestingModule({
      imports: [WelcomePage],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            authenticated: signal(false),
            displayName: signal(''),
            roles: signal([]),
            hasRole: () => false,
            hasAnyRole: () => false,
            login: loginSpy,
            register: registerSpy,
            logout: vi.fn(),
            accountUrl: () => '',
          },
        },
      ],
    }).compileComponents();
  });

  it('renders the hero section', () => {
    const fixture = TestBed.createComponent(WelcomePage);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('app-hero')).toBeTruthy();
    expect(el.querySelector('#hero-title')?.textContent).toContain('hidden experiences');
  });

  it('renders 6 feature cards', () => {
    const fixture = TestBed.createComponent(WelcomePage);
    fixture.detectChanges();
    const cards = fixture.nativeElement.querySelectorAll('app-features .card');
    expect(cards.length).toBe(6);
  });

  it('renders both actors', () => {
    const fixture = TestBed.createComponent(WelcomePage);
    fixture.detectChanges();
    const tabs = fixture.nativeElement.querySelectorAll('app-actors [role="tab"]');
    expect(tabs.length).toBe(2);
    expect(tabs[0].textContent).toContain('Traveler');
    expect(tabs[1].textContent).toContain('Guide');
  });

  it('calls AuthService.login when Log in is clicked', () => {
    const fixture = TestBed.createComponent(WelcomePage);
    fixture.detectChanges();
    const loginBtn: HTMLButtonElement | null = Array.from(
      fixture.nativeElement.querySelectorAll('button'),
    ).find((b) => (b as HTMLButtonElement).textContent?.trim() === 'Log in') as HTMLButtonElement | null;
    expect(loginBtn).toBeTruthy();
    loginBtn!.click();
    expect(loginSpy).toHaveBeenCalledWith('/');
  });

  it('calls AuthService.register when Create account is clicked', () => {
    const fixture = TestBed.createComponent(WelcomePage);
    fixture.detectChanges();
    const btn: HTMLButtonElement | null = Array.from(
      fixture.nativeElement.querySelectorAll('button'),
    ).find((b) => (b as HTMLButtonElement).textContent?.includes('Create account')) as HTMLButtonElement | null;
    expect(btn).toBeTruthy();
    btn!.click();
    expect(registerSpy).toHaveBeenCalledWith('/app/account');
  });
});
