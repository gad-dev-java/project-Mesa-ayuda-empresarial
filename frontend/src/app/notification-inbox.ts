import { DatePipe } from '@angular/common';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { NotificationApiService, NotificationPage } from './notification-api.service';

@Component({
  selector: 'app-notification-inbox',
  imports: [DatePipe, RouterLink],
  template: `
    <h1>Notificaciones</h1>
    <p role="status">{{ unreadCount() }} sin leer</p>
    <label for="unread-only">Mostrar</label>
    <select #filter id="unread-only" [value]="unreadOnly() ? 'true' : 'false'"
      (change)="setUnreadOnly(filter.value === 'true')">
      <option value="false">Todas</option>
      <option value="true">Solo sin leer</option>
    </select>
    @if (error()) { <p role="alert">{{ error() }}</p> }
    @if (loading()) {
      <p>Cargando notificaciones…</p>
    } @else if (result(); as page) {
      <ul>
        @for (item of page.items; track item.id) {
          <li>
            <a [routerLink]="['/tickets', item.ticketId]">{{ item.text }}</a>
            — {{ item.createdAt | date: 'medium' }}
            @if (item.readAt) {
              <span>Leída</span>
            } @else {
              <strong>Sin leer</strong>
              <button type="button" (click)="markRead(item.id)" [disabled]="saving() === item.id">
                Marcar como leída
              </button>
            }
          </li>
        } @empty {
          <li>No hay notificaciones.</li>
        }
      </ul>
      <nav aria-label="Páginas de notificaciones">
        <button type="button" (click)="changePage(-1)" [disabled]="page.page === 0">Anterior</button>
        <span>Página {{ page.page + 1 }}</span>
        <button type="button" (click)="changePage(1)"
          [disabled]="(page.page + 1) * page.size >= page.total">Siguiente</button>
      </nav>
    }
  `,
})
export class NotificationInbox implements OnInit, OnDestroy {
  private readonly api = inject(NotificationApiService);
  private timer?: ReturnType<typeof setInterval>;
  protected readonly result = signal<NotificationPage | null>(null);
  protected readonly unreadCount = signal(0);
  protected readonly unreadOnly = signal(false);
  protected readonly pageIndex = signal(0);
  protected readonly loading = signal(true);
  protected readonly saving = signal<string | null>(null);
  protected readonly error = signal('');

  ngOnInit(): void {
    void this.refresh();
    this.timer = setInterval(() => void this.refresh(), 10000);
  }

  ngOnDestroy(): void {
    if (this.timer) clearInterval(this.timer);
  }

  protected setUnreadOnly(value: boolean): void {
    this.unreadOnly.set(value);
    this.pageIndex.set(0);
    void this.refresh();
  }

  protected changePage(delta: number): void {
    this.pageIndex.update((page) => Math.max(0, page + delta));
    void this.refresh();
  }

  protected async markRead(id: string): Promise<void> {
    if (this.saving()) return;
    this.saving.set(id);
    try {
      await firstValueFrom(this.api.markRead(id));
      await this.refresh();
    } catch {
      this.error.set('No se pudo marcar la notificación como leída.');
    } finally {
      this.saving.set(null);
    }
  }

  protected async refresh(): Promise<void> {
    try {
      const [page, unread] = await Promise.all([
        firstValueFrom(this.api.list(this.unreadOnly(), this.pageIndex())),
        firstValueFrom(this.api.list(true, 0, 1)),
      ]);
      this.result.set(page);
      this.unreadCount.set(unread.total);
      this.error.set('');
    } catch {
      this.error.set('No se pudieron cargar las notificaciones.');
    } finally {
      this.loading.set(false);
    }
  }
}
