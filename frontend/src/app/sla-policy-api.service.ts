import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { TicketPriority } from './ticket-api.service';

export interface SlaPolicy {
  priority: TicketPriority;
  responseMinutes: number;
  resolutionMinutes: number;
  updatedAt: string;
}

@Injectable({ providedIn: 'root' })
export class SlaPolicyApiService {
  private readonly http = inject(HttpClient);
  private readonly url = 'http://localhost:8080/api/v1/sla-policies';

  list() {
    return this.http.get<SlaPolicy[]>(this.url);
  }

  update(priority: TicketPriority, responseMinutes: number, resolutionMinutes: number) {
    return this.http.put<SlaPolicy>(`${this.url}/${priority}`, {
      responseMinutes,
      resolutionMinutes,
    });
  }
}
