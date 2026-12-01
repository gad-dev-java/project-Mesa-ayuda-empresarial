import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { CategoryApiService } from './category-api.service';
import { TicketApiService } from './ticket-api.service';
import { TicketCreate } from './ticket-create';

describe('creación de tickets', () => {
  it('conserva la clave al reintentar y muestra el ticket creado', async () => {
    const calls: { key: string; title: string; categoryId: string }[] = [];
    TestBed.configureTestingModule({
      imports: [TicketCreate],
      providers: [
        {
          provide: CategoryApiService,
          useValue: {
            list: () => of([{ id: 'category-1', name: 'Hardware', active: true }]),
          },
        },
        {
          provide: TicketApiService,
          useValue: {
            create: (payload: { title: string; categoryId: string }, key: string) => {
              calls.push({ key, title: payload.title, categoryId: payload.categoryId });
              return calls.length === 1
                ? throwError(() => ({ status: 0 }))
                : of({
                    id: 'ticket-1',
                    status: 'NEW',
                    responseDueAt: '2026-12-01T13:00:00Z',
                    resolutionDueAt: '2026-12-02T12:00:00Z',
                  });
            },
          },
        },
      ],
    });

    const fixture = TestBed.createComponent(TicketCreate);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const title = fixture.nativeElement.querySelector('#ticket-title') as HTMLInputElement;
    const description = fixture.nativeElement.querySelector(
      '#ticket-description',
    ) as HTMLTextAreaElement;
    const category = fixture.nativeElement.querySelector('#ticket-category') as HTMLSelectElement;
    title.value = 'La impresora no funciona';
    title.dispatchEvent(new Event('input'));
    description.value = 'No puedo imprimir desde mi equipo';
    description.dispatchEvent(new Event('input'));
    category.value = 'category-1';
    category.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    await fixture.whenStable();

    const form = fixture.nativeElement.querySelector('form') as HTMLFormElement;
    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Puedes reintentar');

    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(calls).toHaveLength(2);
    expect(calls[0].key).toBe(calls[1].key);
    expect(calls[0].title).toBe('La impresora no funciona');
    expect(calls[0].categoryId).toBe('category-1');
    expect(fixture.nativeElement.textContent).toContain('Ticket ticket-1 creado en estado NEW');
  });
});
