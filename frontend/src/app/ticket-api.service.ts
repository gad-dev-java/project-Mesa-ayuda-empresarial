import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';

export interface CreateTicketPayload {
  title: string;
  description: string;
  categoryId: string;
  priority: TicketPriority;
}

export interface CreatedTicket {
  id: string;
  status: 'NEW';
  responseDueAt: string;
  resolutionDueAt: string;
}

@Injectable({ providedIn: 'root' })
export class TicketApiService {
  private readonly http = inject(HttpClient);
  private readonly url = 'http://localhost:8080/api/v1/tickets';

  create(payload: CreateTicketPayload, idempotencyKey: string) {
    return this.http.post<CreatedTicket>(this.url, payload, {
      headers: { 'Idempotency-Key': idempotencyKey },
    });
  }
}
