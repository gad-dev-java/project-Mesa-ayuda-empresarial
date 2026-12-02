import { TestBed } from '@angular/core/testing';
import { signal, WritableSignal } from '@angular/core';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from './auth.service';
import { TicketApiService, TicketDetail as TicketDetailModel } from './ticket-api.service';
import { TicketDetail } from './ticket-detail';

describe('asignación desde el detalle', () => {
  it('muestra técnicos al administrador y envía la versión actual', async () => {
    const initial: TicketDetailModel = {
      id: 'ticket-id',
      title: 'Ticket de prueba',
      description: 'Descripción de prueba',
      status: 'NEW',
      priority: 'MEDIUM',
      categoryId: 'category-id',
      requesterId: 'employee-id',
      assigneeId: null,
      createdAt: '2026-12-01T00:00:00Z',
      responseDueAt: '2026-12-01T01:00:00Z',
      resolutionDueAt: '2026-12-02T00:00:00Z',
      comments: [],
      attachments: [],
      history: [],
      version: 3,
    };
    let submitted: unknown;
    TestBed.configureTestingModule({
      imports: [TicketDetail],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: { get: () => initial.id } } },
        },
        {
          provide: AuthService,
          useValue: { session: signal({ userId: 'admin-id', roles: ['ADMIN'] }) },
        },
        {
          provide: TicketApiService,
          useValue: {
            get: () => of(initial),
            technicians: () => of([{ id: 'technician-id', displayName: 'Técnico Uno' }]),
            assign: (...args: unknown[]) => {
              submitted = args;
              return of({
                ...initial,
                status: 'ASSIGNED',
                assigneeId: 'technician-id',
                version: 4,
              });
            },
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(TicketDetail);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    (
      fixture.componentInstance as unknown as { selectedTechnician: WritableSignal<string> }
    ).selectedTechnician.set('technician-id');
    fixture.detectChanges();
    (
      fixture.nativeElement.querySelector(
        'section[aria-label="Asignación de técnico"] button',
      ) as HTMLButtonElement
    ).click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(submitted).toEqual(['ticket-id', 'technician-id', 3, expect.any(String)]);
    expect(fixture.nativeElement.textContent).toContain('Asignación guardada.');
  });
});
