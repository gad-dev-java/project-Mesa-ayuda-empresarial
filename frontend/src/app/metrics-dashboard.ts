import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { MetricsApiService, MetricsOverview } from './metrics-api.service';

const statuses = ['NEW', 'ASSIGNED', 'IN_PROGRESS', 'WAITING_FOR_USER', 'RESOLVED', 'CLOSED'];
const priorities = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];

@Component({
  selector: 'app-metrics-dashboard',
  imports: [DatePipe, DecimalPipe, FormsModule],
  template: `
    <h1>Métricas del servicio</h1>
    <form (ngSubmit)="load()">
      <label for="metrics-from">Desde</label>
      <input id="metrics-from" name="from" type="date" required [(ngModel)]="from" />
      <label for="metrics-to">Hasta</label>
      <input id="metrics-to" name="to" type="date" required [(ngModel)]="to" />
      <button type="submit" [disabled]="loading()">Consultar</button>
    </form>
    @if (error()) { <p role="alert">{{ error() }}</p> }
    @if (loading()) { <p>Cargando métricas…</p> }
    @if (overview(); as metrics) {
      <p>Calculado: {{ metrics.calculatedAt | date: 'medium' }}</p>
      <p>Total de tickets: {{ metrics.total }}</p>
      <p>Primera respuesta vencida: {{ metrics.responseBreached }}</p>
      <p>Resolución vencida: {{ metrics.resolutionBreached }}</p>
      <p>
        Tiempo medio de resolución:
        @if (metrics.averageResolutionMinutes === null) { Sin datos }
        @else { {{ metrics.averageResolutionMinutes | number: '1.0-2' }} minutos }
      </p>
      <section aria-label="Tickets por estado">
        <h2>Por estado</h2>
        <ul>
          @for (status of statuses; track status) {
            <li>{{ status }}: {{ metrics.byStatus[status] }}</li>
          }
        </ul>
      </section>
      <section aria-label="Tickets por prioridad">
        <h2>Por prioridad</h2>
        <ul>
          @for (priority of priorities; track priority) {
            <li>{{ priority }}: {{ metrics.byPriority[priority] }}</li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    form { display: flex; gap: .5rem; align-items: center; flex-wrap: wrap; }
    input, button { padding: .5rem; }
    section { display: inline-block; vertical-align: top; min-width: 14rem; }
  `,
})
export class MetricsDashboard implements OnInit {
  private readonly api = inject(MetricsApiService);
  protected readonly statuses = statuses;
  protected readonly priorities = priorities;
  protected readonly overview = signal<MetricsOverview | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal('');
  protected to = new Date().toISOString().slice(0, 10);
  protected from = new Date(Date.now() - 29 * 86_400_000).toISOString().slice(0, 10);

  ngOnInit(): void {
    void this.load();
  }

  protected async load(): Promise<void> {
    this.error.set('');
    if (!this.from || !this.to || this.from > this.to) {
      this.error.set('Selecciona un rango de fechas válido.');
      return;
    }
    this.loading.set(true);
    try {
      this.overview.set(await firstValueFrom(this.api.overview(this.from, this.to)));
    } catch (failure: unknown) {
      this.overview.set(null);
      this.error.set(failure instanceof HttpErrorResponse && failure.status === 400
        ? 'El rango de fechas no es válido.'
        : 'No se pudieron consultar las métricas.');
    } finally {
      this.loading.set(false);
    }
  }
}
