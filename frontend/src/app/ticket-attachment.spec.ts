import { HttpErrorResponse, HttpEventType } from '@angular/common/http';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from './auth.service';
import { TicketApiService, TicketDetail as TicketDetailModel, TicketAttachment } from './ticket-api.service';
import { TicketDetail } from './ticket-detail';

describe('subida de adjuntos', () => {
  it('pide otra URL cuando la primera expiró y muestra el adjunto confirmado', async () => {
    const attachment: TicketAttachment = {
      id: 'second', fileName: 'proof.png', contentType: 'image/png', sizeBytes: 3,
      state: 'READY', thumbnailAvailable: false, thumbnailUrl: null,
      createdAt: '2026-12-01T00:00:00Z',
    };
    const ticket: TicketDetailModel = {
      id: 'ticket-id', title: 'Ticket de prueba', description: 'Descripción suficiente',
      status: 'NEW', priority: 'MEDIUM', categoryId: 'category-id',
      requesterId: 'employee-id', assigneeId: null, createdAt: '2026-12-01T00:00:00Z',
      responseDueAt: '2026-12-01T01:00:00Z', resolutionDueAt: '2026-12-02T00:00:00Z',
      comments: [], attachments: [], history: [], version: 0,
    };
    let presigns = 0;
    let uploads = 0;
    let completed = '';
    let reads = 0;
    TestBed.configureTestingModule({
      imports: [TicketDetail],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => ticket.id } } } },
        { provide: AuthService, useValue: { session: signal({ userId: 'employee-id', roles: ['EMPLEADO'] }) } },
        { provide: TicketApiService, useValue: {
          get: () => of(reads++ === 0 ? ticket : { ...ticket, attachments: [attachment] }),
          presignAttachment: () => of({ attachmentId: ++presigns === 1 ? 'first' : 'second',
            uploadUrl: 'http://localhost:8333/upload', uploadHeaders: { 'Content-Type': 'image/png' },
            expiresAt: '2026-12-01T00:05:00Z' }),
          uploadAttachment: () => ++uploads === 1
            ? throwError(() => new HttpErrorResponse({ status: 403 }))
            : of({ type: HttpEventType.Response }),
          completeAttachment: (_ticketId: string, id: string) => { completed = id; return of(attachment); },
        } },
      ],
    });
    const fixture = TestBed.createComponent(TicketDetail);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const component = fixture.componentInstance as unknown as {
      selectAttachment: (file: File) => void;
      uploadAttachment: () => Promise<void>;
    };
    component.selectAttachment(new File([new Uint8Array([1, 2, 3])], 'proof.png', { type: 'image/png' }));
    await component.uploadAttachment();
    fixture.detectChanges();
    expect(presigns).toBe(2);
    expect(uploads).toBe(2);
    expect(completed).toBe('second');
    expect(fixture.nativeElement.textContent).toContain('Adjunto guardado.');
    expect(fixture.nativeElement.textContent).toContain('proof.png');
  });
});
