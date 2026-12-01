import { Component, OnInit, inject, output, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { Category, CategoryApiService } from './category-api.service';

@Component({
  selector: 'app-category-picker',
  template: `
    <h1>Categorías disponibles</h1>
    <label for="ticket-category">Categoría del ticket</label>
    <select
      id="ticket-category"
      [disabled]="loading() || categories().length === 0"
      (change)="select($event)"
    >
      <option value="">Selecciona una categoría</option>
      @for (category of categories(); track category.id) {
        <option [value]="category.id">{{ category.name }}</option>
      }
    </select>
    @if (loading()) {
      <p>Cargando categorías…</p>
    }
    @if (error()) {
      <p role="alert">{{ error() }}</p>
    }
    @if (!loading() && !error() && categories().length === 0) {
      <p>No hay categorías activas.</p>
    }
    @if (selectedName()) {
      <p>Seleccionaste: {{ selectedName() }}</p>
    }
  `,
  styles: `
    select {
      display: block;
      margin-top: 0.5rem;
      padding: 0.5rem;
      min-width: 16rem;
    }
  `,
})
export class CategoryPicker implements OnInit {
  readonly categorySelected = output<string | null>();
  private readonly api = inject(CategoryApiService);
  protected readonly categories = signal<Category[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly selectedName = signal('');

  async ngOnInit(): Promise<void> {
    try {
      this.categories.set(await firstValueFrom(this.api.list()));
    } catch {
      this.error.set('No se pudieron cargar las categorías.');
    } finally {
      this.loading.set(false);
    }
  }

  protected select(event: Event): void {
    const id = (event.target as HTMLSelectElement).value;
    this.selectedName.set(this.categories().find((category) => category.id === id)?.name ?? '');
    this.categorySelected.emit(id || null);
  }
}
