import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

export interface NotificationItem {
  id: string;
  ticketId: string;
  type: string;
  text: string;
  createdAt: string;
  readAt: string | null;
}

export interface NotificationPage {
  items: NotificationItem[];
  page: number;
  size: number;
  total: number;
}

@Injectable({ providedIn: 'root' })
export class NotificationApiService {
  private readonly http = inject(HttpClient);
  private readonly url = 'http://localhost:8080/api/v1/notifications';

  list(unreadOnly: boolean, page: number, size = 20) {
    return this.http.get<NotificationPage>(this.url, {
      params: { unreadOnly, page, size },
    });
  }

  markRead(id: string) {
    return this.http.patch<void>(`${this.url}/${encodeURIComponent(id)}/read`, null);
  }
}
