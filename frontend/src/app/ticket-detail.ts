import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthService } from './auth.service';
import { TicketApiService, TicketDetail as TicketDetailModel, Technician } from './ticket-api.service';

@Component({
  selector: 'app-ticket-detail',
  imports: [DatePipe, RouterLink],
  template: `
    <a routerLink="/tickets">Volver a tickets</a>
    @if (error()) {
      <p role="alert">{{ error() }}</p>
    } @else if (ticket(); as item) {
      <h1>{{ item.title }}</h1>
      <p>Estado: {{ item.status }} · Prioridad: {{ item.priority }}</p>
      <p>{{ item.description }}</p>
      <p>Creado: {{ item.createdAt | date: 'medium' }}</p>
      <p>Primera respuesta: {{ item.responseDueAt | date: 'medium' }}</p>
      <p>Resolución: {{ item.resolutionDueAt | date: 'medium' }}</p>
      @if (isAdmin()) {
        <section aria-label="Asignación de técnico">
          <h2>{{ item.assigneeId ? 'Reasignar técnico' : 'Asignar técnico' }}</h2>
          @if (assignmentError()) { <p role="alert">{{ assignmentError() }}</p> }
          @if (assignmentSuccess()) { <p role="status">{{ assignmentSuccess() }}</p> }
          <label for="technician">Técnico activo</label>
          <select #selector id="technician" [value]="selectedTechnician()"
                  (change)="selectedTechnician.set(selector.value)" [disabled]="assigning()">
            <option value="">Selecciona un técnico</option>
            @for (technician of technicians(); track technician.id) {
              <option [value]="technician.id">{{ technician.displayName }}</option>
            }
          </select>
          <button type="button" (click)="assign()"
                  [disabled]="!selectedTechnician() || assigning() || item.status === 'RESOLVED' || item.status === 'CLOSED'">
            {{ assigning() ? 'Guardando…' : 'Guardar asignación' }}
          </button>
        </section>
      }
      <h2>Historial</h2>
      <ul>
        @for (entry of item.history; track entry.id) {
          <li>{{ entry.action }} — {{ entry.createdAt | date: 'medium' }}</li>
        } @empty {
          <li>Sin cambios registrados.</li>
        }
      </ul>
      <h2>Comentarios</h2>
      <p>
        {{ item.comments.length ? item.comments.length + ' comentario(s)' : 'Sin comentarios.' }}
      </p>
      <h2>Adjuntos</h2>
      <p>
        {{ item.attachments.length ? item.attachments.length + ' adjunto(s)' : 'Sin adjuntos.' }}
      </p>
    } @else {
      <p>Cargando ticket…</p>
    }
  `,
})
export class TicketDetail implements OnInit {
  private readonly api = inject(TicketApiService);
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  protected readonly ticket = signal<TicketDetailModel | null>(null);
  protected readonly error = signal('');
  protected readonly technicians = signal<Technician[]>([]);
  protected readonly assignmentError = signal('');
  protected readonly assignmentSuccess = signal('');
  protected readonly assigning = signal(false);
  protected readonly selectedTechnician = signal('');

  protected isAdmin(): boolean {
    return this.auth.session()?.roles.includes('ADMIN') ?? false;
  }

  async ngOnInit(): Promise<void> {
    const id = this.route.snapshot.paramMap.get('ticketId');
    if (!id) {
      this.error.set('Ticket no encontrado.');
      return;
    }
    try {
      const item = await firstValueFrom(this.api.get(id));
      this.ticket.set(item);
      this.selectedTechnician.set(item.assigneeId ?? '');
      if (this.isAdmin()) {
        this.technicians.set(await firstValueFrom(this.api.technicians()));
      }
    } catch (failure: unknown) {
      this.error.set(
        failure instanceof HttpErrorResponse && failure.status === 404
          ? 'Ticket no encontrado.'
          : 'No se pudo consultar el ticket.',
      );
    }
  }

  protected async assign(): Promise<void> {
    const item = this.ticket();
    if (!item || !this.selectedTechnician() || this.assigning()) return;
    this.assignmentError.set('');
    this.assignmentSuccess.set('');
    this.assigning.set(true);
    try {
      const updated = await firstValueFrom(this.api.assign(
        item.id, this.selectedTechnician(), item.version, crypto.randomUUID(),
      ));
      this.ticket.set(updated);
      this.assignmentSuccess.set('Asignación guardada.');
    } catch (failure: unknown) {
      const status = failure instanceof HttpErrorResponse ? failure.status : 0;
      this.assignmentError.set(status === 409
        ? 'El ticket cambió o ya no permite asignaciones. Recarga la página.'
        : status === 422
          ? 'El usuario seleccionado ya no es un técnico activo.'
          : 'No se pudo guardar la asignación.');
    } finally {
      this.assigning.set(false);
    }
  }
}
