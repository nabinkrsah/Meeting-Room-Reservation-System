import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthSessionService } from '../services/auth-session.service';
import { jwtAuthInterceptor } from './jwt-auth.interceptor';

describe('jwtAuthInterceptor', () => {
  let httpMock: HttpTestingController;
  let httpClient: HttpClient;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([jwtAuthInterceptor])), provideHttpClientTesting()]
    });
    httpMock = TestBed.inject(HttpTestingController);
    httpClient = TestBed.inject(HttpClient);
  });

  afterEach(() => httpMock.verify());

  it('attaches Authorization and X-Request-Id to authenticated /api requests', () => {
    TestBed.inject(AuthSessionService).setSession({
      accessToken: 'abc.def.ghi',
      tokenType: 'Bearer',
      expiresInSeconds: 100,
      user: { email: 'employee@demo.internal', name: 'Alex', role: 'EMPLOYEE' }
    });

    httpClient.get('/api/rooms').subscribe();
    const req = httpMock.expectOne('/api/rooms');

    expect(req.request.headers.get('Authorization')).toBe('Bearer abc.def.ghi');
    expect(req.request.headers.get('X-Request-Id')).toBeTruthy();
    req.flush({});
  });

  it('does not attach Authorization to the login call', () => {
    httpClient.post('/api/auth/login', {}).subscribe();
    const req = httpMock.expectOne('/api/auth/login');

    expect(req.request.headers.has('Authorization')).toBeFalse();
    req.flush({});
  });
});
