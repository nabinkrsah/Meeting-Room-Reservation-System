import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { ApiProblemDetail } from '../models/problem-detail.model';
import { AuthSessionService } from '../services/auth-session.service';
import { ToastService } from '../services/toast.service';

export const errorHandlingInterceptor: HttpInterceptorFn = (req, next) => {
  const toast = inject(ToastService);
  const session = inject(AuthSessionService);
  const router = inject(Router);

  return next(req).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse)) {
        return throwError(() => error);
      }

      const problem = isProblemDetail(error.error) ? error.error : undefined;
      const detail = problem?.detail ?? 'Something went wrong. Please try again.';

      switch (error.status) {
        case 401:
          session.clearSession();
          toast.error('Your session has expired. Please sign in again.');
          router.navigate(['/login']);
          break;
        case 403:
          toast.error(detail || 'You do not have permission to do that.');
          break;
        case 409:
          // Booking conflicts are handled inline by the component that triggered the request
          // (e.g. the Instant Booking panel), so no generic toast here.
          break;
        case 0:
          toast.error('Cannot reach the server. Check your connection and try again.');
          break;
        default:
          toast.error(detail);
      }

      return throwError(() => error);
    })
  );
};

function isProblemDetail(value: unknown): value is ApiProblemDetail {
  return typeof value === 'object' && value !== null && ('detail' in value || 'title' in value);
}
