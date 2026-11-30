import { Component, inject } from '@angular/core';
import { AuthService } from './auth.service';

@Component({
  selector: 'app-home',
  template: `
    <h1>Mesa de ayuda empresarial</h1>
    @if (auth.session(); as session) {
      <p>Sesión activa para {{ session.userId }}.</p>
      <p>
        Selecciona una sección de la navegación. Los flujos de tickets se agregarán en sus
        historias.
      </p>
    } @else if (auth.forbidden()) {
      <p>Solicita al administrador que asigne un rol a tu cuenta.</p>
      <button type="button" (click)="auth.logout()">Cerrar sesión</button>
    } @else {
      <p>Inicia sesión para acceder según tu rol.</p>
      <button type="button" (click)="auth.login()">Iniciar sesión</button>
    }
  `,
})
export class Home {
  protected readonly auth = inject(AuthService);
}
