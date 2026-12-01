import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService, Role } from './auth.service';

export const roleGuard =
  (role: Role): CanActivateFn =>
  () => {
    const auth = inject(AuthService);
    return (auth.session()?.roles.includes(role) ?? false)
      ? true
      : inject(Router).createUrlTree(['/']);
  };

export const ticketReaderGuard: CanActivateFn = () => {
  const roles = inject(AuthService).session()?.roles ?? [];
  return roles.some((role) => ['EMPLEADO', 'TECNICO', 'ADMIN'].includes(role))
    ? true
    : inject(Router).createUrlTree(['/']);
};
