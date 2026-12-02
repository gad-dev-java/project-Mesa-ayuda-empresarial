import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { Category, CategoryApiService } from './category-api.service';
import { TicketApiService, TicketPage, TicketPriority, TicketStatus } from './ticket-api.service';

@Component({
  selector: 'app-ticket-list',
  imports: [FormsModule, RouterLink, DatePipe],
  template: `
    <h1>Tickets</h1>
    @if (breachedOnly) { <h2>Tickets con SLA vencido</h2> }
    <form (ngSubmit)="search()">
      <label for="ticket-breached-filter">Solo vencidos</label>
      <input id="ticket-breached-filter" type="checkbox" name="breached" [(ngModel)]="breachedOnly" />
      <label for="ticket-status">Estado</label>
      <select id="ticket-status" name="status" [(ngModel)]="statusFilter">
        <option value="">Todos</option>
        <option value="NEW">Nuevo</option>
        <option value="ASSIGNED">Asignado</option>
        <option value="IN_PROGRESS">En progreso</option>
        <option value="WAITING_FOR_USER">Esperando usuario</option>
        <option value="RESOLVED">Resuelto</option>
        <option value="CLOSED">Cerrado</option>
      </select>
      <label for="ticket-priority-filter">Prioridad</label>
      <select id="ticket-priority-filter" name="priority" [(ngModel)]="priorityFilter">
        <option value="">Todas</option>
        <option value="LOW">Baja</option>
        <option value="MEDIUM">Media</option>
        <option value="HIGH">Alta</option>
        <option value="CRITICAL">Crítica</option>
      </select>
      <label for="ticket-category-filter">Categoría</label>
      <select id="ticket-category-filter" name="category" [(ngModel)]="categoryFilter">
        <option value="">Todas</option>
        @for (category of categories(); track category.id) {
          <option [value]="category.id">{{ category.name }}</option>
        }
      </select>
      <label for="ticket-text">Texto</label>
      <input id="ticket-text" name="q" [(ngModel)]="textFilter" maxlength="100" />
      <button type="submit" [disabled]="loading()">Buscar</button>
    </form>
    @if (error()) {
      <p role="alert">{{ error() }}</p>
    }
    @if (categoryError()) {
      <p role="alert">{{ categoryError() }}</p>
    }
    @if (loading()) {
      <p>Cargando tickets…</p>
    } @else if (page(); as result) {
      <p>{{ result.total }} ticket(s) encontrado(s).</p>
      <ul>
        @for (ticket of result.items; track ticket.id) {
          <li>
            <a [routerLink]="['/tickets', ticket.id]">{{ ticket.title }}</a>
            — {{ ticket.status }} — {{ ticket.priority }} — {{ ticket.createdAt | date: 'medium' }}
            @if (ticket.responseBreached) { <strong> · Primera respuesta vencida</strong> }
            @if (ticket.resolutionBreached) { <strong> · Resolución vencida</strong> }
          </li>
        } @empty {
          <li>No hay tickets para estos filtros.</li>
        }
      </ul>
      <nav aria-label="Páginas de tickets">
        <button type="button" (click)="changePage(-1)" [disabled]="result.page === 0">
          Anterior
        </button>
        <span>Página {{ result.page + 1 }}</span>
        <button
          type="button"
          (click)="changePage(1)"
          [disabled]="(result.page + 1) * result.size >= result.total"
        >
          Siguiente
        </button>
      </nav>
    }
  `,
  styles: `
    form {
      display: flex;
      flex-wrap: wrap;
      gap: 0.5rem;
      align-items: center;
    }
    input,
    select {
      padding: 0.5rem;
    }
    li {
      margin: 0.65rem 0;
    }
    nav {
      display: flex;
      gap: 0.75rem;
      align-items: center;
    }
  `,
})
export class TicketList implements OnInit {
  private readonly api = inject(TicketApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly categoryApi = inject(CategoryApiService);
  protected readonly page = signal<TicketPage | null>(null);
  protected readonly categories = signal<Category[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly categoryError = signal('');
  protected statusFilter: TicketStatus | '' = '';
  protected priorityFilter: TicketPriority | '' = '';
  protected categoryFilter = '';
  protected textFilter = '';
  protected breachedOnly = this.route.snapshot.queryParamMap.get('breached') === 'true';
  private currentPage = 0;

  async ngOnInit(): Promise<void> {
    try {
      this.categories.set(await firstValueFrom(this.categoryApi.list()));
    } catch {
      this.categoryError.set('No se pudieron cargar las categorías.');
    }
    await this.load();
  }

  protected async search(): Promise<void> {
    this.currentPage = 0;
    await this.load();
  }

  protected async changePage(delta: number): Promise<void> {
    this.currentPage = Math.max(0, this.currentPage + delta);
    await this.load();
  }

  private async load(): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    try {
      this.page.set(
        await firstValueFrom(
          this.api.list({
            status: this.statusFilter || undefined,
            priority: this.priorityFilter || undefined,
            categoryId: this.categoryFilter || undefined,
            q: this.textFilter.trim() || undefined,
            breached: this.breachedOnly,
            page: this.currentPage,
            size: 20,
          }),
        ),
      );
    } catch {
      this.error.set('No se pudieron consultar los tickets.');
    } finally {
      this.loading.set(false);
    }
  }
}
