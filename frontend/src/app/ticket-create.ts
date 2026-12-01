import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { CategoryPicker } from './category-picker';
import {
  CreateTicketPayload,
  CreatedTicket,
  TicketApiService,
  TicketPriority,
} from './ticket-api.service';

@Component({
  selector: 'app-ticket-create',
  imports: [CategoryPicker, DatePipe, FormsModule],
  template: `
    <h1>Crear ticket</h1>
    @if (created(); as ticket) {
      <p role="status">Ticket {{ ticket.id }} creado en estado {{ ticket.status }}.</p>
      <p>Primera respuesta: {{ ticket.responseDueAt | date: 'medium' }}</p>
      <p>Resolución: {{ ticket.resolutionDueAt | date: 'medium' }}</p>
      <button type="button" (click)="reset()">Crear otro ticket</button>
    } @else {
      <form (ngSubmit)="submit()">
        <label for="ticket-title">Título</label>
        <input
          id="ticket-title"
          name="title"
          [(ngModel)]="title"
          required
          minlength="5"
          maxlength="150"
        />
        <label for="ticket-description">Descripción</label>
        <textarea
          id="ticket-description"
          name="description"
          [(ngModel)]="description"
          required
          minlength="10"
          maxlength="10000"
        ></textarea>
        <app-category-picker (categorySelected)="categoryId = $event" />
        <label for="ticket-priority">Prioridad</label>
        <select id="ticket-priority" name="priority" [(ngModel)]="priority">
          <option value="LOW">Baja</option>
          <option value="MEDIUM">Media</option>
          <option value="HIGH">Alta</option>
          <option value="CRITICAL">Crítica</option>
        </select>
        <button type="submit" [disabled]="pending() || !categoryId">Crear ticket</button>
      </form>
      @if (error()) {
        <p role="alert">{{ error() }}</p>
      }
    }
  `,
  styles: `
    form {
      display: grid;
      gap: 0.5rem;
      max-width: 38rem;
    }
    input,
    textarea,
    select {
      padding: 0.5rem;
    }
    textarea {
      min-height: 8rem;
    }
  `,
})
export class TicketCreate {
  private readonly api = inject(TicketApiService);
  protected readonly pending = signal(false);
  protected readonly error = signal('');
  protected readonly created = signal<CreatedTicket | null>(null);
  protected title = '';
  protected description = '';
  protected categoryId: string | null = null;
  protected priority: TicketPriority = 'MEDIUM';
  private lastPayload = '';
  private lastKey = '';

  protected async submit(): Promise<void> {
    if (!this.categoryId || this.pending()) return;
    const payload: CreateTicketPayload = {
      title: this.title.trim(),
      description: this.description.trim(),
      categoryId: this.categoryId,
      priority: this.priority,
    };
    const fingerprint = JSON.stringify(payload);
    if (fingerprint !== this.lastPayload) {
      this.lastPayload = fingerprint;
      this.lastKey = crypto.randomUUID();
    }
    this.pending.set(true);
    this.error.set('');
    try {
      this.created.set(await firstValueFrom(this.api.create(payload, this.lastKey)));
    } catch (failure: unknown) {
      const status = (failure as { status?: number }).status;
      this.error.set(
        status === 422
          ? 'La categoría ya no está activa. Selecciona otra.'
          : status === 409
            ? 'Esta solicitud cambió. Intenta de nuevo.'
            : status === 503
              ? 'No hay una política SLA disponible para esta prioridad.'
              : 'No se pudo crear el ticket. Puedes reintentar.',
      );
    } finally {
      this.pending.set(false);
    }
  }

  protected reset(): void {
    this.created.set(null);
    this.title = '';
    this.description = '';
    this.categoryId = null;
    this.lastPayload = '';
    this.lastKey = '';
  }
}
