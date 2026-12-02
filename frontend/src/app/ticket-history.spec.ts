import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from './auth.service';
import { TicketApiService, TicketDetail as TicketDetailModel } from './ticket-api.service';
import { TicketDetail } from './ticket-detail';

describe('historial del ticket', () => {
  it('presenta acciones ordenadas, actor, cambio y motivo', async () => {
    const ticket: TicketDetailModel = {
      id: 'ticket-id',
      title: 'Impresora',
      description: 'No imprime',
      status: 'ASSIGNED',
      priority: 'HIGH',
      categoryId: 'category-id',
      requesterId: 'employee-id',
      assigneeId: 'technician-id',
      createdAt: '2026-12-01T00:00:00Z',
      responseDueAt: '2026-12-01T01:00:00Z',
      resolutionDueAt: '2026-12-02T00:00:00Z',
      comments: [],
      attachments: [],
      version: 2,
      history: [
        {
          id: 'h1',
          action: 'CREATED',
          actorId: 'employee-id',
          oldValue: null,
          newValue: 'NEW',
          reason: null,
          createdAt: '2026-12-01T00:00:00Z',
        },
        {
          id: 'h2',
          action: 'PRIORITY_CHANGED',
          actorId: 'admin-id',
          oldValue: 'MEDIUM',
          newValue: 'HIGH',
          reason: 'Impacto mayor',
          createdAt: '2026-12-01T00:01:00Z',
        },
        {
          id: 'h3',
          action: 'FIRST_RESPONSE',
          actorId: 'technician-id',
          oldValue: null,
          newValue: 'comment-id',
          reason: null,
          createdAt: '2026-12-01T00:02:00Z',
        },
        {
          id: 'h4',
          action: 'SLA_BREACHED',
          actorId: '00000000-0000-0000-0000-000000000000',
          oldValue: null,
          newValue: 'RESOLUTION',
          reason: null,
          createdAt: '2026-12-01T00:03:00Z',
        },
      ],
    };
    TestBed.configureTestingModule({
      imports: [TicketDetail],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => ticket.id } } } },
        {
          provide: AuthService,
          useValue: { session: signal({ userId: 'employee-id', roles: ['EMPLEADO'] }) },
        },
        { provide: TicketApiService, useValue: { get: () => of(ticket) } },
      ],
    });
    const fixture = TestBed.createComponent(TicketDetail);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const entries = [
      ...fixture.nativeElement.querySelectorAll('section[aria-label="Historial del ticket"] ol li'),
    ].map((entry: Element) => entry.textContent?.replace(/\s+/g, ' ').trim());
    expect(entries).toHaveLength(4);
    expect(entries[0]).toContain('Ticket creado');
    expect(entries[0]).toContain('Tú');
    expect(entries[1]).toContain('Prioridad actualizada');
    expect(entries[1]).toContain('MEDIUM → HIGH');
    expect(entries[1]).toContain('Motivo: Impacto mayor');
    expect(entries[2]).toContain('Primera respuesta pública');
    expect(entries[2]).not.toContain('comment-id');
    expect(entries[3]).toContain('Plazo SLA incumplido');
    expect(entries[3]).toContain('Sistema');
  });
});
