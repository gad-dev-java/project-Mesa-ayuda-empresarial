import { Routes } from '@angular/router';
import { roleGuard } from './role.guard';
import { Home } from './home';
import { RoleHome } from './role-home';

export const routes: Routes = [
  { path: '', component: Home },
  {
    path: 'empleado',
    component: RoleHome,
    canActivate: [roleGuard('EMPLEADO')],
    data: { label: 'Empleado' },
  },
  {
    path: 'tecnico',
    component: RoleHome,
    canActivate: [roleGuard('TECNICO')],
    data: { label: 'Técnico' },
  },
  {
    path: 'admin',
    component: RoleHome,
    canActivate: [roleGuard('ADMIN')],
    data: { label: 'Administración' },
  },
  { path: '**', redirectTo: '' },
];
