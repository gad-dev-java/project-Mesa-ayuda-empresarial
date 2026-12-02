import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { CategoryApiService } from './category-api.service';
import { TicketApiService, TicketFilters, TicketPage } from './ticket-api.service';
import { TicketList } from './ticket-list';

describe('lista de tickets', () => {
  it('envía filtros, pagina y abre el detalle visible', async () => {
    const calls: TicketFilters[] = [];
    const page: TicketPage = {
      items: [
        {
          id: 'ticket-1',
          title: 'Mi impresora',
          status: 'NEW',
          priority: 'HIGH',
          categoryId: 'category-1',
          requesterId: 'alice',
          assigneeId: null,
          createdAt: '2026-12-01T12:00:00Z',
          responseDueAt: '2026-12-01T13:00:00Z',
          resolutionDueAt: '2026-12-02T12:00:00Z',
          responseBreached: true,
          resolutionBreached: false,
        },
      ],
      page: 0,
      size: 20,
      total: 21,
    };
    TestBed.configureTestingModule({
      imports: [TicketList],
      providers: [
        provideRouter([]),
        {
          provide: CategoryApiService,
          useValue: { list: () => of([{ id: 'category-1', name: 'Hardware' }]) },
        },
        {
          provide: TicketApiService,
          useValue: {
            list: (filters: TicketFilters) => {
              calls.push(filters);
              return of({ ...page, page: filters.page });
            },
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(TicketList);
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 0));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('21 ticket(s)');
    expect(fixture.nativeElement.querySelector('a[href="/tickets/ticket-1"]')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Primera respuesta vencida');

    const breached = fixture.nativeElement.querySelector('#ticket-breached-filter') as HTMLInputElement;
    breached.checked = true;
    breached.dispatchEvent(new Event('change'));
    fixture.nativeElement.querySelector('form').dispatchEvent(
      new Event('submit', { bubbles: true, cancelable: true }),
    );
    await fixture.whenStable();
    expect(calls.at(-1)?.breached).toBe(true);

    const input = fixture.nativeElement.querySelector('#ticket-text') as HTMLInputElement;
    input.value = ' impresora ';
    input.dispatchEvent(new Event('input'));
    fixture.nativeElement
      .querySelector('form')
      .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(calls.at(-1)?.q).toBe('impresora');
    expect(calls.at(-1)?.page).toBe(0);

    const buttons = fixture.nativeElement.querySelectorAll(
      'nav[aria-label="Páginas de tickets"] button',
    );
    (buttons[1] as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(calls.at(-1)?.page).toBe(1);
  });
});
