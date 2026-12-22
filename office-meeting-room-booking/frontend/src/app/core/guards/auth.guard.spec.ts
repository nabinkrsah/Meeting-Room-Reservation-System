import { TestBed } from '@angular/core/testing';
import { Router, UrlTree } from '@angular/router';
import { AuthSessionService } from '../services/auth-session.service';
import { authGuard } from './auth.guard';

describe('authGuard', () => {
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [{ provide: Router, useValue: { createUrlTree: (commands: unknown[]) => ({ commands } as unknown as UrlTree) } }]
    });
  });

  it('allows navigation when authenticated', () => {
    const session = TestBed.inject(AuthSessionService);
    session.setSession({
      accessToken: 't',
      tokenType: 'Bearer',
      expiresInSeconds: 100,
      user: { email: 'employee@demo.internal', name: 'Alex', role: 'EMPLOYEE' }
    });

    const result = TestBed.runInInjectionContext(() => authGuard({} as never, {} as never));
    expect(result).toBeTrue();
  });

  it('redirects to /login when not authenticated', () => {
    const result = TestBed.runInInjectionContext(() => authGuard({} as never, {} as never));
    expect(result).not.toBe(true);
  });
});
