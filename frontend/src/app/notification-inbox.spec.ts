import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { NotificationApiService, NotificationItem } from './notification-api.service';
import { NotificationInbox } from './notification-inbox';

describe('bandeja de notificaciones', () => {
  it('muestra solo el resultado autorizado y marca una notificación como leída', async () => {
    const item: NotificationItem = {
      id: 'notification-id', ticketId: 'ticket-id', type: 'TicketAssigned',
      text: 'Ticket asignado', createdAt: '2026-12-01T00:00:00Z', readAt: null,
    };
    let marked = false;
    TestBed.configureTestingModule({
      imports: [NotificationInbox],
      providers: [
        provideRouter([]),
        { provide: NotificationApiService, useValue: {
          list: (unreadOnly: boolean) => of({
            items: unreadOnly ? [] : [{ ...item, readAt: marked ? item.createdAt : null }],
            page: 0, size: 20, total: unreadOnly ? (marked ? 0 : 1) : 1,
          }),
          markRead: (id: string) => { expect(id).toBe(item.id); marked = true; return of(void 0); },
        } },
      ],
    });
    const fixture = TestBed.createComponent(NotificationInbox);
    fixture.detectChanges();
    await fixture.whenStable();
    await new Promise<void>((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('1 sin leer');
    const button = fixture.nativeElement.querySelector('li button') as HTMLButtonElement;
    button.click();
    await fixture.whenStable();
    await new Promise<void>((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    expect(marked).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('0 sin leer');
    expect(fixture.nativeElement.querySelector('li button')).toBeNull();
    fixture.destroy();
  });
});
