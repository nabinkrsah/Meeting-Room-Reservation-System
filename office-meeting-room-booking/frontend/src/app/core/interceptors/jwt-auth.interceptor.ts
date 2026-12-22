import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { AuthSessionService } from '../services/auth-session.service';

const PUBLIC_AUTH_PATHS = ['/api/auth/login', '/api/auth/register'];

export const jwtAuthInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.includes('/api/')) {
    return next(req);
  }

  const requestId = crypto.randomUUID();
  let headers = req.headers.set('X-Request-Id', requestId);

  const isPublicAuthCall = PUBLIC_AUTH_PATHS.some((path) => req.url.includes(path));
  if (!isPublicAuthCall) {
    const token = inject(AuthSessionService).getToken();
    if (token) {
      headers = headers.set('Authorization', `Bearer ${token}`);
    }
  }

  return next(req.clone({ headers }));
};
