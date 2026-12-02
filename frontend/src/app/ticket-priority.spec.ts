import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from './auth.service';
import { TicketApiService, TicketDetail as TicketDetailModel } from './ticket-api.service';
import { TicketDetail } from './ticket-detail';

describe('cambio de prioridad', () => {
  const ticket: TicketDetailModel = {
    id: 'ticket-id',
    title: 'Impresora',
    description: 'No imprime',
    status: 'ASSIGNED',
    priority: 'MEDIUM',
    categoryId: 'category-id',
    requesterId: 'employee-id',
    assigneeId: 'technician-id',
    createdAt: '2026-12-01T00:00:00Z',
    responseDueAt: '2026-12-01T01:00:00Z',
    resolutionDueAt: '2026-12-02T00:00:00Z',
    comments: [],
    attachments: [],
    history: [],
    version: 2,
  };

  function setup(roles: string[], item = ticket) {
    const submitted: unknown[][] = [];
    TestBed.configureTestingModule({
      imports: [TicketDetail],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => item.id } } } },
        { provide: AuthService, useValue: { session: signal({ userId: 'admin-id', roles }) } },
        {
          provide: TicketApiService,
          useValue: {
            get: () => of(item),
            technicians: () => of([]),
            changePriority: (...args: unknown[]) => {
              submitted.push(args);
              return of({ ...item, priority: 'HIGH', version: 3 });
            },
          },
        },
      ],
    });
    return { fixture: TestBed.createComponent(TicketDetail), submitted };
  }

  it('envía motivo y versión, y muestra la prioridad con plazos originales', async () => {
    const { fixture, submitted } = setup(['ADMIN']);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const panel = fixture.nativeElement.querySelector(
      'section[aria-label="Cambiar prioridad del ticket"]',
    ) as HTMLElement;
    const button = panel.querySelector('button') as HTMLButtonElement;
    expect(button.disabled).toBe(true);
    const select = panel.querySelector('select') as HTMLSelectElement;
    select.value = 'HIGH';
    select.dispatchEvent(new Event('change'));
    const reason = panel.querySelector('textarea') as HTMLTextAreaElement;
    reason.value = '  Impacto elevado  ';
    reason.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(button.disabled).toBe(false);
    button.click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(submitted).toEqual([['ticket-id', 'HIGH', 'Impacto elevado', 2, expect.any(String)]]);
    expect(fixture.nativeElement.textContent).toContain('Prioridad: HIGH');
    expect(fixture.nativeElement.textContent).toContain('Los plazos SLA originales se conservan.');
    expect(fixture.nativeElement.textContent).toContain(
      'Los plazos SLA mostrados son los fijados al crear',
    );
  });

  it('oculta el control a usuarios no ADMIN', async () => {
    const { fixture: employee } = setup(['EMPLEADO']);
    employee.detectChanges();
    await employee.whenStable();
    employee.detectChanges();
    expect(
      employee.nativeElement.querySelector('section[aria-label="Cambiar prioridad del ticket"]'),
    ).toBeNull();
  });

  it('oculta el control a tickets cerrados', async () => {
    const { fixture: closed } = setup(['ADMIN'], { ...ticket, status: 'CLOSED' });
    closed.detectChanges();
    await closed.whenStable();
    closed.detectChanges();
    expect(
      closed.nativeElement.querySelector('section[aria-label="Cambiar prioridad del ticket"]'),
    ).toBeNull();
  });
});
