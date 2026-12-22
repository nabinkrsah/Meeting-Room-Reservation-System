import { TestBed } from '@angular/core/testing';
import { LoginResponse } from '../models/user.model';
import { AuthSessionService } from './auth-session.service';

describe('AuthSessionService', () => {
  let service: AuthSessionService;

  const sampleResponse: LoginResponse = {
    accessToken: 'sample.jwt.token',
    tokenType: 'Bearer',
    expiresInSeconds: 28800,
    user: { email: 'employee@demo.internal', name: 'Alex Rivera', role: 'EMPLOYEE' }
  };

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({});
    service = TestBed.inject(AuthSessionService);
  });

  it('starts unauthenticated with no stored session', () => {
    expect(service.isAuthenticated()).toBeFalse();
    expect(service.getToken()).toBeNull();
  });

  it('becomes authenticated after setSession and persists to sessionStorage', () => {
    service.setSession(sampleResponse);

    expect(service.isAuthenticated()).toBeTrue();
    expect(service.getToken()).toBe('sample.jwt.token');
    expect(service.user()?.email).toBe('employee@demo.internal');
    expect(sessionStorage.getItem('reservehub.accessToken')).toBe('sample.jwt.token');
  });

  it('identifies OFFICE_ADMIN role correctly', () => {
    service.setSession({ ...sampleResponse, user: { ...sampleResponse.user, role: 'OFFICE_ADMIN' } });
    expect(service.isAdmin()).toBeTrue();
  });

  it('clearSession resets state and sessionStorage', () => {
    service.setSession(sampleResponse);
    service.clearSession();

    expect(service.isAuthenticated()).toBeFalse();
    expect(service.getToken()).toBeNull();
    expect(sessionStorage.getItem('reservehub.accessToken')).toBeNull();
  });
});
