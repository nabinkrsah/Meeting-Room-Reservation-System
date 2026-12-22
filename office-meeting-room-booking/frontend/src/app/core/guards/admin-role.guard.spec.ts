import { TestBed } from '@angular/core/testing';
import { Router, UrlTree } from '@angular/router';
import { AuthSessionService } from '../services/auth-session.service';
import { adminRoleGuard } from './admin-role.guard';

describe('adminRoleGuard', () => {
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [{ provide: Router, useValue: { createUrlTree: (commands: unknown[]) => ({ commands } as unknown as UrlTree) } }]
    });
  });

  function login(role: 'EMPLOYEE' | 'OFFICE_ADMIN'): void {
    TestBed.inject(AuthSessionService).setSession({
      accessToken: 't',
      tokenType: 'Bearer',
      expiresInSeconds: 100,
      user: { email: 'user@demo.internal', name: 'User', role }
    });
  }

  it('allows OFFICE_ADMIN through', () => {
    login('OFFICE_ADMIN');
    const result = TestBed.runInInjectionContext(() => adminRoleGuard({} as never, {} as never));
    expect(result).toBeTrue();
  });

  it('redirects EMPLOYEE away from the admin area', () => {
    login('EMPLOYEE');
    const result = TestBed.runInInjectionContext(() => adminRoleGuard({} as never, {} as never));
    expect(result).not.toBe(true);
  });

  it('redirects unauthenticated users to /login', () => {
    const result = TestBed.runInInjectionContext(() => adminRoleGuard({} as never, {} as never));
    expect(result).not.toBe(true);
  });
});
