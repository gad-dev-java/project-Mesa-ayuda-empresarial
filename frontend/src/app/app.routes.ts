import { Routes } from '@angular/router';
import { roleGuard, ticketReaderGuard } from './role.guard';
import { Home } from './home';
import { RoleHome } from './role-home';
import { CategoryAdmin } from './category-admin';
import { CategoryPicker } from './category-picker';
import { TicketCreate } from './ticket-create';
import { TicketList } from './ticket-list';
import { TicketDetail } from './ticket-detail';
import { NotificationInbox } from './notification-inbox';
import { SlaPolicyAdmin } from './sla-policy-admin';
import { MetricsDashboard } from './metrics-dashboard';

export const routes: Routes = [
  { path: '', component: Home },
  { path: 'tickets', component: TicketList, canActivate: [ticketReaderGuard] },
  { path: 'tickets/:ticketId', component: TicketDetail, canActivate: [ticketReaderGuard] },
  { path: 'notifications', component: NotificationInbox, canActivate: [ticketReaderGuard] },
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
  {
    path: 'admin/sla',
    component: SlaPolicyAdmin,
    canActivate: [roleGuard('ADMIN')],
  },
  {
    path: 'admin/metrics',
    component: MetricsDashboard,
    canActivate: [roleGuard('ADMIN')],
  },
  { path: '**', redirectTo: '' },
];
