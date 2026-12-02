import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { SlaPolicyApiService } from './sla-policy-api.service';
import { TicketPriority } from './ticket-api.service';

interface SlaPolicyDraft {
  priority: TicketPriority;
  responseMinutes: number;
  resolutionMinutes: number;
  updatedAt: string | null;
  missing: boolean;
}

const priorities: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];

@Component({
  selector: 'app-sla-policy-admin',
  imports: [DatePipe, FormsModule],
  template: `
    <h1>Políticas SLA</h1>
    <p>Los cambios se aplican a tickets nuevos; los plazos de tickets existentes se conservan.</p>
    @if (message()) {
      <p role="status">{{ message() }}</p>
    }
    @if (error()) {
      <p role="alert">{{ error() }}</p>
    }
    @if (loading()) {
      <p>Cargando políticas…</p>
    } @else {
      @for (policy of policies(); track policy.priority) {
        <form (ngSubmit)="save(policy)" [attr.aria-label]="'Política ' + policy.priority">
          <h2>{{ policy.priority }}</h2>
          @if (policy.missing) {
            <p>Falta esta política. Guárdala para habilitar tickets de esta prioridad.</p>
          }
          <label>
            Primera respuesta (minutos)
            <input
              type="number"
              name="responseMinutes"
              min="1"
              step="1"
              required
              [(ngModel)]="policy.responseMinutes"
              [disabled]="saving() !== null"
            />
          </label>
          <label>
            Resolución (minutos)
            <input
              type="number"
              name="resolutionMinutes"
              min="1"
              step="1"
              required
              [(ngModel)]="policy.resolutionMinutes"
              [disabled]="saving() !== null"
            />
          </label>
          <button type="submit" [disabled]="saving() !== null">
            {{ saving() === policy.priority ? 'Guardando…' : 'Guardar' }}
          </button>
          @if (policy.updatedAt) {
            <p>Última actualización: {{ policy.updatedAt | date: 'medium' }}</p>
          }
        </form>
      }
    }
  `,
  styles: `
    form {
      border: 1px solid #bbb;
      padding: 1rem;
      margin: 1rem 0;
      display: flex;
      gap: 1rem;
      align-items: center;
      flex-wrap: wrap;
    }
    form h2 {
      width: 100%;
      margin: 0;
    }
    form label {
      display: grid;
      gap: 0.3rem;
    }
    form input {
      width: 7rem;
      padding: 0.4rem;
    }
    form p {
      width: 100%;
      margin: 0;
    }
  `,
})
export class SlaPolicyAdmin implements OnInit {
  private readonly api = inject(SlaPolicyApiService);
  protected readonly policies = signal<SlaPolicyDraft[]>([]);
  protected readonly loading = signal(true);
  protected readonly saving = signal<TicketPriority | null>(null);
  protected readonly message = signal('');
  protected readonly error = signal('');

  async ngOnInit(): Promise<void> {
    try {
      const current = await firstValueFrom(this.api.list());
      this.policies.set(
        priorities.map((priority) => {
          const found = current.find((policy) => policy.priority === priority);
          return found
            ? { ...found, missing: false }
            : {
                priority,
                responseMinutes: 1,
                resolutionMinutes: 1,
                updatedAt: null,
                missing: true,
              };
        }),
      );
    } catch {
      this.error.set('No se pudieron cargar las políticas SLA.');
    } finally {
      this.loading.set(false);
    }
  }

  protected async save(policy: SlaPolicyDraft): Promise<void> {
    if (this.saving()) return;
    this.message.set('');
    this.error.set('');
    if (
      !Number.isInteger(policy.responseMinutes) ||
      policy.responseMinutes < 1 ||
      !Number.isInteger(policy.resolutionMinutes) ||
      policy.resolutionMinutes < policy.responseMinutes
    ) {
      this.error.set(
        'Los plazos deben ser positivos y la resolución no puede ser menor que la primera respuesta.',
      );
      return;
    }
    this.saving.set(policy.priority);
    try {
      const saved = await firstValueFrom(
        this.api.update(policy.priority, policy.responseMinutes, policy.resolutionMinutes),
      );
      this.policies.update((items) =>
        items.map((item) =>
          item.priority === saved.priority ? { ...saved, missing: false } : item,
        ),
      );
      this.message.set(`Política ${saved.priority} actualizada.`);
    } catch (failure: unknown) {
      this.error.set(
        failure instanceof HttpErrorResponse && failure.status === 400
          ? 'Los plazos de la política no son válidos.'
          : 'No se pudo guardar la política SLA.',
      );
    } finally {
      this.saving.set(null);
    }
  }
}
