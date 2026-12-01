import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { Category, CategoryApiService } from './category-api.service';

@Component({
  selector: 'app-category-admin',
  imports: [FormsModule],
  template: `
    <h1>Administrar categorías</h1>
    <form (ngSubmit)="create()">
      <label for="category-name">Nombre</label>
      <input
        id="category-name"
        name="name"
        [(ngModel)]="name"
        minlength="2"
        maxlength="80"
        required
      />
      <button type="submit" [disabled]="busy()">Crear categoría</button>
    </form>
    @if (message()) {
      <p role="status">{{ message() }}</p>
    }
    @if (error()) {
      <p role="alert">{{ error() }}</p>
    }
    <h2>Categorías</h2>
    @if (loading()) {
      <p>Cargando categorías…</p>
    }
    <ul>
      @for (category of categories(); track category.id) {
        <li>
          {{ category.name }} — {{ category.active ? 'Activa' : 'Inactiva' }}
          <button type="button" [disabled]="busy()" (click)="setActive(category)">
            {{ category.active ? 'Desactivar' : 'Reactivar' }}
          </button>
        </li>
      }
    </ul>
  `,
  styles: `
    form {
      display: flex;
      gap: 0.75rem;
      align-items: center;
      flex-wrap: wrap;
    }
    input {
      padding: 0.5rem;
    }
    li {
      margin: 0.75rem 0;
    }
    li button {
      margin-left: 0.75rem;
    }
  `,
})
export class CategoryAdmin implements OnInit {
  private readonly api = inject(CategoryApiService);
  protected readonly categories = signal<Category[]>([]);
  protected readonly busy = signal(false);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly message = signal('');
  protected name = '';

  async ngOnInit(): Promise<void> {
    await this.reload();
  }

  protected async create(): Promise<void> {
    if (this.busy()) return;
    this.error.set('');
    this.message.set('');
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.create(this.name.trim()));
      this.name = '';
      this.message.set('Categoría creada.');
      await this.reload();
    } catch (error) {
      this.error.set(
        error instanceof HttpErrorResponse && error.status === 409
          ? 'Ya existe una categoría con ese nombre.'
          : 'No se pudo crear la categoría.',
      );
    } finally {
      this.busy.set(false);
    }
  }

  protected async setActive(category: Category): Promise<void> {
    if (this.busy()) return;
    this.error.set('');
    this.message.set('');
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.setActive(category.id, !category.active));
      this.message.set(category.active ? 'Categoría desactivada.' : 'Categoría reactivada.');
      await this.reload();
    } catch {
      this.error.set('No se pudo cambiar el estado de la categoría.');
    } finally {
      this.busy.set(false);
    }
  }

  private async reload(): Promise<void> {
    this.loading.set(true);
    try {
      this.categories.set(await firstValueFrom(this.api.list(true)));
    } catch {
      this.error.set('No se pudieron cargar las categorías.');
    } finally {
      this.loading.set(false);
    }
  }
}
