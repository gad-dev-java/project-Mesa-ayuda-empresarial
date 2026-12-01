import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from './auth.service';
import { TicketApiService, TicketDetail as TicketDetailModel } from './ticket-api.service';
import { TicketDetail } from './ticket-detail';

describe('conversación de un ticket', () => {
  it('permite al solicitante comentar públicamente y refresca la conversación', async () => {
    const initial: TicketDetailModel = {
      id: 'ticket-id',
      title: 'Ticket de prueba',
      description: 'Descripción de prueba',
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
      version: 1,
    };
    const comment = {
      id: 'comment-id',
      authorId: 'employee-id',
      body: 'Necesito ayuda',
      visibility: 'PUBLIC' as const,
      createdAt: '2026-12-01T00:10:00Z',
    };
    let submitted: unknown;
    let reads = 0;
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
          useValue: { session: signal({ userId: 'employee-id', roles: ['EMPLEADO'] }) },
        },
        {
          provide: TicketApiService,
          useValue: {
            get: () => of(reads++ === 0 ? initial : { ...initial, comments: [comment] }),
            addComment: (...args: unknown[]) => {
              submitted = args;
              return of(comment);
            },
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(TicketDetail);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const textarea = fixture.nativeElement.querySelector('#comment-body') as HTMLTextAreaElement;
    textarea.value = 'Necesito ayuda';
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    const button = [...fixture.nativeElement.querySelectorAll('button')].find((element: Element) =>
      element.textContent?.includes('Publicar comentario'),
    ) as HTMLButtonElement;
    button.click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(submitted).toEqual(['ticket-id', 'Necesito ayuda', 'PUBLIC', expect.any(String)]);
    expect(fixture.nativeElement.textContent).toContain('Necesito ayuda');
    expect(fixture.nativeElement.querySelector('#comment-visibility')).toBeNull();
  });
});
