import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { TicketApiService, TicketDetail as TicketDetailModel } from './ticket-api.service';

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
  private readonly route = inject(ActivatedRoute);
  protected readonly ticket = signal<TicketDetailModel | null>(null);
  protected readonly error = signal('');

  async ngOnInit(): Promise<void> {
    const id = this.route.snapshot.paramMap.get('ticketId');
    if (!id) {
      this.error.set('Ticket no encontrado.');
      return;
    }
    try {
      this.ticket.set(await firstValueFrom(this.api.get(id)));
    } catch (failure: unknown) {
      this.error.set(
        failure instanceof HttpErrorResponse && failure.status === 404
          ? 'Ticket no encontrado.'
          : 'No se pudo consultar el ticket.',
      );
    }
  }
}
