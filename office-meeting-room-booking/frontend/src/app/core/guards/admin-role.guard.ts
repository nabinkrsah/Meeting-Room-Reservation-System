import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthSessionService } from '../services/auth-session.service';
import { ToastService } from '../services/toast.service';

export const adminRoleGuard: CanActivateFn = () => {
  const session = inject(AuthSessionService);
  const router = inject(Router);

  if (!session.isAuthenticated()) {
    return router.createUrlTree(['/login']);
  }
  if (session.isAdmin()) {
    return true;
  }

  inject(ToastService).warning('That area is for office admins only.');
  return router.createUrlTree(['/explore']);
};
