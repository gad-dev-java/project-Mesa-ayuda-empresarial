import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';

@Component({
  selector: 'app-role-home',
  imports: [RouterLink],
  template: `<h1>Área de {{ label }}</h1>
    @if (label !== 'Empleado') {
      <a routerLink="/tickets" [queryParams]="{ breached: true }">Ver tickets con SLA vencido</a>
    }`,
})
export class RoleHome {
  protected readonly label = inject(ActivatedRoute).snapshot.data['label'] as string;
}
