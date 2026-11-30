import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

@Component({
  selector: 'app-role-home',
  template: `<h1>Área de {{ label }}</h1>
    <p>Acceso habilitado. Las funciones de esta área llegan en otras historias.</p>`,
})
export class RoleHome {
  protected readonly label = inject(ActivatedRoute).snapshot.data['label'] as string;
}
