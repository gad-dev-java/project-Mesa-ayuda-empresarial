import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type TicketStatus =
  'NEW' | 'ASSIGNED' | 'IN_PROGRESS' | 'WAITING_FOR_USER' | 'RESOLVED' | 'CLOSED';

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

export interface TicketSummary {
  id: string;
  title: string;
  status: TicketStatus;
  priority: TicketPriority;
  categoryId: string;
  requesterId: string;
  assigneeId: string | null;
  createdAt: string;
  responseDueAt: string;
  resolutionDueAt: string;
  firstRespondedAt?: string | null;
  resolvedAt?: string | null;
  responseBreached?: boolean;
  resolutionBreached?: boolean;
}

export interface TicketHistoryItem {
  id: string;
  action: string;
  actorId: string;
  oldValue: string | null;
  newValue: string | null;
  reason: string | null;
  createdAt: string;
}

export interface TicketComment {
  id: string;
  authorId: string;
  body: string;
  visibility: 'PUBLIC' | 'INTERNAL';
  createdAt: string;
}

export interface TicketAttachment {
  id: string;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  state: 'READY';
  thumbnailAvailable: boolean;
  thumbnailUrl: string | null;
  createdAt: string;
}

export interface PresignedAttachment {
  attachmentId: string;
  uploadUrl: string;
  uploadHeaders: Record<string, string>;
  expiresAt: string;
}

export interface TicketDetail extends TicketSummary {
  description: string;
  comments: TicketComment[];
  attachments: TicketAttachment[];
  history: TicketHistoryItem[];
  version: number;
}

export interface Technician {
  id: string;
  displayName: string;
}

export interface TicketPage {
  items: TicketSummary[];
  page: number;
  size: number;
  total: number;
}

export interface TicketFilters {
  status?: TicketStatus;
  priority?: TicketPriority;
  categoryId?: string;
  q?: string;
  breached?: boolean;
  page: number;
  size: number;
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

  list(filters: TicketFilters) {
    const params: Record<string, string> = {
      page: String(filters.page),
      size: String(filters.size),
    };
    if (filters.status) params['status'] = filters.status;
    if (filters.priority) params['priority'] = filters.priority;
    if (filters.categoryId) params['categoryId'] = filters.categoryId;
    if (filters.q) params['q'] = filters.q;
    if (filters.breached) params['breached'] = 'true';
    return this.http.get<TicketPage>(this.url, { params });
  }

  get(id: string) {
    return this.http.get<TicketDetail>(`${this.url}/${encodeURIComponent(id)}`);
  }

  technicians() {
    return this.http.get<Technician[]>('http://localhost:8080/api/v1/technicians');
  }

  assign(id: string, assigneeId: string, expectedVersion: number, idempotencyKey: string) {
    return this.http.post<TicketDetail>(
      `${this.url}/${encodeURIComponent(id)}/assign`,
      { assigneeId, expectedVersion },
      { headers: { 'Idempotency-Key': idempotencyKey } },
    );
  }

  changePriority(
    id: string,
    priority: TicketPriority,
    reason: string,
    expectedVersion: number,
    idempotencyKey: string,
  ) {
    return this.http.patch<TicketDetail>(
      `${this.url}/${encodeURIComponent(id)}/priority`,
      { priority, reason, expectedVersion },
      { headers: { 'Idempotency-Key': idempotencyKey } },
    );
  }

  transition(
    id: string,
    newStatus: TicketStatus,
    reason: string | null,
    expectedVersion: number,
    idempotencyKey: string,
  ) {
    return this.http.post<TicketDetail>(
      `${this.url}/${encodeURIComponent(id)}/transition`,
      { newStatus, reason, expectedVersion },
      { headers: { 'Idempotency-Key': idempotencyKey } },
    );
  }

  addComment(id: string, body: string, visibility: 'PUBLIC' | 'INTERNAL', key: string) {
    return this.http.post<TicketComment>(
      `${this.url}/${encodeURIComponent(id)}/comments`,
      { body, visibility },
      { headers: { 'Idempotency-Key': key } },
    );
  }

  presignAttachment(ticketId: string, file: File) {
    return this.http.post<PresignedAttachment>(
      `${this.url}/${encodeURIComponent(ticketId)}/attachments/presign`,
      { fileName: file.name, contentType: file.type, sizeBytes: file.size },
    );
  }

  uploadAttachment(url: string, file: File, headers: Record<string, string>) {
    return this.http.put(url, file, { headers, observe: 'events', reportProgress: true });
  }

  completeAttachment(ticketId: string, attachmentId: string) {
    return this.http.post<TicketAttachment>(
      `${this.url}/${encodeURIComponent(ticketId)}/attachments/${encodeURIComponent(attachmentId)}/complete`,
      null,
    );
  }

  attachmentDownloadUrl(ticketId: string, attachmentId: string) {
    return this.http.get<{ downloadUrl: string; expiresAt: string }>(
      `${this.url}/${encodeURIComponent(ticketId)}/attachments/${encodeURIComponent(attachmentId)}/download-url`,
    );
  }
}
