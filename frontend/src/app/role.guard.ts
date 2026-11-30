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
