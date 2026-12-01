import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from './auth.service';
import { TicketApiService, TicketDetail as TicketDetailModel } from './ticket-api.service';
import { TicketDetail } from './ticket-detail';

describe('transiciones de tickets', () => {
  const ticket: TicketDetailModel = {
    id: 'ticket-id',
    title: 'Ticket de prueba',
    description: 'Descripción de prueba',
    status: 'ASSIGNED',
    priority: 'MEDIUM',
    categoryId: 'category-id',
    requesterId: 'requester-id',
    assigneeId: 'technician-id',
    createdAt: '2026-12-01T00:00:00Z',
    responseDueAt: '2026-12-01T01:00:00Z',
    resolutionDueAt: '2026-12-02T00:00:00Z',
    comments: [],
    attachments: [],
    history: [],
    version: 2,
  };

  function setup(userId: string) {
    const submitted: unknown[][] = [];
    TestBed.configureTestingModule({
      imports: [TicketDetail],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => ticket.id } } } },
        { provide: AuthService, useValue: { session: signal({ userId, roles: ['TECNICO'] }) } },
        {
          provide: TicketApiService,
          useValue: {
            get: () => of(ticket),
            transition: (...args: unknown[]) => {
              submitted.push(args);
              return of({ ...ticket, status: 'IN_PROGRESS', version: 3 });
            },
          },
        },
      ],
    });
    return { fixture: TestBed.createComponent(TicketDetail), submitted };
  }

  it('permite al técnico asignado iniciar con la versión consultada', async () => {
    const { fixture, submitted } = setup('technician-id');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('button') as HTMLButtonElement).click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(submitted).toEqual([['ticket-id', 'IN_PROGRESS', null, 2, expect.any(String)]]);
    expect(fixture.nativeElement.textContent).toContain('Estado actualizado.');
  });

  it('oculta acciones al técnico no asignado', async () => {
    const { fixture, submitted } = setup('other-id');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(
      fixture.nativeElement.querySelector('section[aria-label="Cambiar estado del ticket"]'),
    ).toBeNull();
    expect(submitted).toEqual([]);
  });
});
