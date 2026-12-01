import { Routes } from '@angular/router';
import { roleGuard } from './role.guard';
import { Home } from './home';
import { RoleHome } from './role-home';
import { CategoryAdmin } from './category-admin';
import { CategoryPicker } from './category-picker';
import { TicketCreate } from './ticket-create';

export const routes: Routes = [
  { path: '', component: Home },
  {
    path: 'empleado',
    component: RoleHome,
    canActivate: [roleGuard('EMPLEADO')],
    data: { label: 'Empleado' },
  },
  {
    path: 'empleado/categorias',
    component: CategoryPicker,
    canActivate: [roleGuard('EMPLEADO')],
  },
  {
    path: 'empleado/nuevo-ticket',
    component: TicketCreate,
    canActivate: [roleGuard('EMPLEADO')],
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
  {
    path: 'admin/categorias',
    component: CategoryAdmin,
    canActivate: [roleGuard('ADMIN')],
  },
  { path: '**', redirectTo: '' },
];
