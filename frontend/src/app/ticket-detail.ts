import { DatePipe } from '@angular/common';
import { HttpErrorResponse, HttpEventType } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom, lastValueFrom, tap } from 'rxjs';
import { AuthService } from './auth.service';
import { slaStatus } from './sla-status';
import {
  TicketApiService,
  TicketDetail as TicketDetailModel,
  TicketHistoryItem,
  TicketPriority,
  Technician,
  TicketStatus,
} from './ticket-api.service';

interface TransitionAction {
  status: TicketStatus;
  label: string;
}

@Component({
  selector: 'app-ticket-detail',
  imports: [DatePipe, RouterLink],
  template: `
    <a routerLink="/tickets">Volver a tickets</a>
    @if (error()) {
      <p role="alert">{{ error() }}</p>
    } @else if (ticket(); as item) {
      <h1>{{ item.title }}</h1>
      <p>Estado: {{ item.status }} · Prioridad: {{ item.priority }}</p>
      <p>{{ item.description }}</p>
      <p>Creado: {{ item.createdAt | date: 'medium' }}</p>
      <p>
        Primera respuesta, vence: {{ item.responseDueAt | date: 'medium' }} ·
        {{ responseStatus(item) }}
      </p>
      <p>
        Resolución, vence: {{ item.resolutionDueAt | date: 'medium' }} ·
        {{ resolutionStatus(item) }}
      </p>
      <p>Los plazos SLA mostrados son los fijados al crear el ticket.</p>
      @if (isAdmin()) {
        @if (item.status !== 'CLOSED') {
          <section aria-label="Cambiar prioridad del ticket">
            <h2>Cambiar prioridad</h2>
            @if (priorityError()) {
              <p role="alert">{{ priorityError() }}</p>
            }
            @if (prioritySuccess()) {
              <p role="status">{{ prioritySuccess() }}</p>
            }
            <label for="new-priority">Nueva prioridad</label>
            <select
              #priorityInput
              id="new-priority"
              [value]="selectedPriority()"
              (change)="selectedPriority.set(asPriority(priorityInput.value))"
              [disabled]="prioritySaving()"
            >
              <option value="LOW">Baja</option>
              <option value="MEDIUM">Media</option>
              <option value="HIGH">Alta</option>
              <option value="CRITICAL">Crítica</option>
            </select>
            <label for="priority-reason">Motivo</label>
            <textarea
              #priorityReasonInput
              id="priority-reason"
              maxlength="500"
              [value]="priorityReason()"
              (input)="priorityReason.set(priorityReasonInput.value)"
            ></textarea>
            <button
              type="button"
              (click)="changePriority()"
              [disabled]="prioritySaving() || selectedPriority() === item.priority || !priorityReason().trim()"
            >
              {{ prioritySaving() ? 'Guardando…' : 'Guardar prioridad' }}
            </button>
          </section>
        }
        <section aria-label="Asignación de técnico">
          <h2>{{ item.assigneeId ? 'Reasignar técnico' : 'Asignar técnico' }}</h2>
          @if (assignmentError()) {
            <p role="alert">{{ assignmentError() }}</p>
          }
          @if (assignmentSuccess()) {
            <p role="status">{{ assignmentSuccess() }}</p>
          }
          <label for="technician">Técnico activo</label>
          <select
            #selector
            id="technician"
            [value]="selectedTechnician()"
            (change)="selectedTechnician.set(selector.value)"
            [disabled]="assigning()"
          >
            <option value="">Selecciona un técnico</option>
            @for (technician of technicians(); track technician.id) {
              <option [value]="technician.id">{{ technician.displayName }}</option>
            }
          </select>
          <button
            type="button"
            (click)="assign()"
            [disabled]="
              !selectedTechnician() ||
              assigning() ||
              item.status === 'RESOLVED' ||
              item.status === 'CLOSED'
            "
          >
            {{ assigning() ? 'Guardando…' : 'Guardar asignación' }}
          </button>
        </section>
      }
      @if (transitionActions(); as actions) {
        @if (actions.length) {
          <section aria-label="Cambiar estado del ticket">
            <h2>Cambiar estado</h2>
            @if (transitionError()) {
              <p role="alert">{{ transitionError() }}</p>
            }
            @if (transitionSuccess()) {
              <p role="status">{{ transitionSuccess() }}</p>
            }
            <label for="transition-reason">Motivo (opcional)</label>
            <textarea
              #reason
              id="transition-reason"
              maxlength="500"
              [value]="transitionReason()"
              (input)="transitionReason.set(reason.value)"
            ></textarea>
            @for (action of actions; track action.status) {
              <button
                type="button"
                (click)="transition(action.status)"
                [disabled]="transitioning()"
              >
                {{ action.label }}
              </button>
            }
          </section>
        }
      }
      <section aria-label="Historial del ticket">
        <h2>Historial</h2>
        <ol>
          @for (entry of item.history; track entry.id) {
            <li>
              <strong>{{ historyLabel(entry) }}</strong>
              · <time [attr.datetime]="entry.createdAt">{{ entry.createdAt | date: 'medium' }}</time>
              · {{ actorLabel(entry.actorId, item) }}
              @if (historyChange(entry); as change) {
                · {{ change }}
              }
              @if (entry.reason) {
                · Motivo: {{ entry.reason }}
              }
            </li>
          } @empty {
            <li>Sin cambios registrados.</li>
          }
        </ol>
      </section>
      <h2>Comentarios</h2>
      <ul>
        @for (comment of item.comments; track comment.id) {
          <li>
            <strong>{{ comment.visibility === 'INTERNAL' ? 'Nota interna' : 'Comentario' }}</strong>
            · {{ comment.createdAt | date: 'medium' }} · {{ comment.body }}
          </li>
        } @empty {
          <li>Sin comentarios.</li>
        }
      </ul>
      @if (item.status !== 'CLOSED' && canComment()) {
        <section aria-label="Escribir comentario">
          <h3>Escribir comentario</h3>
          @if (commentError()) {
            <p role="alert">{{ commentError() }}</p>
          }
          @if (commentSuccess()) {
            <p role="status">{{ commentSuccess() }}</p>
          }
          <label for="comment-body">Mensaje</label>
          <textarea
            #commentInput
            id="comment-body"
            maxlength="5000"
            [value]="commentBody()"
            (input)="commentBody.set(commentInput.value)"
          ></textarea>
          @if (canWriteInternal()) {
            <label for="comment-visibility">Visibilidad</label>
            <select
              #visibilityInput
              id="comment-visibility"
              [value]="commentVisibility()"
              (change)="
                commentVisibility.set(visibilityInput.value === 'INTERNAL' ? 'INTERNAL' : 'PUBLIC')
              "
            >
              <option value="PUBLIC">Público</option>
              <option value="INTERNAL">Nota interna</option>
            </select>
          }
          <button
            type="button"
            (click)="addComment()"
            [disabled]="commentSaving() || !commentBody().trim()"
          >
            {{ commentSaving() ? 'Guardando…' : 'Publicar comentario' }}
          </button>
        </section>
      }
      <h2>Adjuntos</h2>
      @if (attachmentError()) { <p role="alert">{{ attachmentError() }}</p> }
      @if (attachmentSuccess()) { <p role="status">{{ attachmentSuccess() }}</p> }
      <ul>
        @for (attachment of item.attachments; track attachment.id) {
          <li>
            @if (attachment.thumbnailUrl) {
              <img [src]="attachment.thumbnailUrl" [alt]="'Miniatura de ' + attachment.fileName"
                width="160" height="160" />
            }
            {{ attachment.fileName }} ({{ attachment.sizeBytes }} bytes)
            <button type="button" (click)="downloadAttachment(attachment.id)">Descargar</button>
          </li>
        } @empty { <li>Sin adjuntos.</li> }
      </ul>
      <button type="button" (click)="refreshAttachments()">Actualizar adjuntos</button>
      @if (item.status !== 'CLOSED' && canComment()) {
        <section aria-label="Subir adjunto">
          <label for="attachment-file">PNG, JPEG o PDF (máximo 10 MiB; cinco por ticket)</label>
          <input #attachmentInput id="attachment-file" type="file"
            accept="image/png,image/jpeg,application/pdf"
            (change)="selectAttachment(attachmentInput.files?.item(0) ?? null)" />
          <button type="button" (click)="uploadAttachment()"
            [disabled]="!attachmentFile() || attachmentSaving() || item.attachments.length >= 5">
            {{ attachmentSaving() ? 'Subiendo…' : 'Subir adjunto' }}
          </button>
          @if (attachmentSaving()) { <p role="status">{{ uploadProgress() }} %</p> }
        </section>
      }
    } @else {
      <p>Cargando ticket…</p>
    }
  `,
})
export class TicketDetail implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  private readonly api = inject(TicketApiService);
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  protected readonly commentBody = signal('');
  protected readonly commentVisibility = signal<'PUBLIC' | 'INTERNAL'>('PUBLIC');
  protected readonly commentSaving = signal(false);
  protected readonly commentError = signal('');
  protected readonly commentSuccess = signal('');
  protected readonly ticket = signal<TicketDetailModel | null>(null);
  protected readonly now = signal(Date.now());
  protected readonly error = signal('');
  protected readonly technicians = signal<Technician[]>([]);
  protected readonly assignmentError = signal('');
  protected readonly assignmentSuccess = signal('');
  protected readonly assigning = signal(false);
  protected readonly selectedTechnician = signal('');
  protected readonly selectedPriority = signal<TicketPriority>('MEDIUM');
  protected readonly priorityReason = signal('');
  protected readonly prioritySaving = signal(false);
  protected readonly priorityError = signal('');
  protected readonly prioritySuccess = signal('');
  protected readonly transitionReason = signal('');
  protected readonly transitionError = signal('');
  protected readonly transitionSuccess = signal('');
  protected readonly transitioning = signal(false);
  protected readonly attachmentFile = signal<File | null>(null);
  protected readonly attachmentSaving = signal(false);
  protected readonly attachmentError = signal('');
  protected readonly attachmentSuccess = signal('');
  protected readonly uploadProgress = signal(0);

  constructor() {
    const timer = setInterval(() => this.now.set(Date.now()), 60_000);
    this.destroyRef.onDestroy(() => clearInterval(timer));
  }

  protected responseStatus(item: TicketDetailModel): string {
    return slaStatus(item.responseDueAt, item.firstRespondedAt, this.now());
  }

  protected resolutionStatus(item: TicketDetailModel): string {
    return slaStatus(item.resolutionDueAt, item.resolvedAt, this.now());
  }

  protected historyLabel(entry: TicketHistoryItem): string {
    switch (entry.action) {
      case 'CREATED': return 'Ticket creado';
      case 'ASSIGNED': return 'Técnico asignado';
      case 'REASSIGNED': return 'Técnico reasignado';
      case 'STATUS_CHANGED': return 'Estado actualizado';
      case 'PRIORITY_CHANGED': return 'Prioridad actualizada';
      case 'FIRST_RESPONSE': return 'Primera respuesta pública';
      case 'PUBLIC_COMMENT_ADDED': return 'Comentario público';
      case 'INTERNAL_NOTE_ADDED': return 'Nota interna';
      case 'SLA_BREACHED': return 'Plazo SLA incumplido';
      default: return entry.action;
    }
  }

  protected historyChange(entry: TicketHistoryItem): string {
    if (entry.action === 'STATUS_CHANGED' || entry.action === 'PRIORITY_CHANGED') {
      return `${entry.oldValue ?? '—'} → ${entry.newValue ?? '—'}`;
    }
    if (entry.action === 'SLA_BREACHED') {
      return entry.newValue === 'FIRST_RESPONSE' ? 'Primera respuesta' : 'Resolución';
    }
    if (entry.action === 'ASSIGNED' || entry.action === 'REASSIGNED') {
      return `Técnico: ${entry.newValue ?? '—'}`;
    }
    return '';
  }

  protected actorLabel(actorId: string, item: TicketDetailModel): string {
    if (actorId === '00000000-0000-0000-0000-000000000000') return 'Sistema';
    if (actorId === this.auth.session()?.userId) return 'Tú';
    if (actorId === item.requesterId) return 'Solicitante';
    if (actorId === item.assigneeId) return 'Técnico asignado';
    return actorId;
  }

  protected isAdmin(): boolean {
    return this.auth.session()?.roles.includes('ADMIN') ?? false;
  }

  protected asPriority(value: string): TicketPriority {
    return value as TicketPriority;
  }

  protected transitionActions(): TransitionAction[] {
    const item = this.ticket();
    const session = this.auth.session();
    if (!item || !session) return [];
    const requester = session.roles.includes('EMPLEADO') && session.userId === item.requesterId;
    const staff =
      session.roles.includes('ADMIN') ||
      (session.roles.includes('TECNICO') && session.userId === item.assigneeId);
    if (item.status === 'RESOLVED') {
      if (requester)
        return [
          { status: 'CLOSED', label: 'Cerrar' },
          { status: 'IN_PROGRESS', label: 'Reabrir' },
        ];
      return session.roles.includes('ADMIN') ? [{ status: 'CLOSED', label: 'Cerrar' }] : [];
    }
    if (!staff) return [];
    switch (item.status) {
      case 'ASSIGNED':
        return [{ status: 'IN_PROGRESS', label: 'Iniciar atención' }];
      case 'IN_PROGRESS':
        return [
          { status: 'WAITING_FOR_USER', label: 'Esperar respuesta' },
          { status: 'RESOLVED', label: 'Resolver' },
        ];
      case 'WAITING_FOR_USER':
        return [{ status: 'IN_PROGRESS', label: 'Reanudar' }];
      default:
        return [];
    }
  }

  async ngOnInit(): Promise<void> {
    const id = this.route.snapshot.paramMap.get('ticketId');
    if (!id) {
      this.error.set('Ticket no encontrado.');
      return;
    }
    try {
      const item = await firstValueFrom(this.api.get(id));
      this.ticket.set(item);
      this.selectedPriority.set(item.priority);
      this.selectedTechnician.set(item.assigneeId ?? '');
      if (this.isAdmin()) {
        this.technicians.set(await firstValueFrom(this.api.technicians()));
      }
    } catch (failure: unknown) {
      this.error.set(
        failure instanceof HttpErrorResponse && failure.status === 404
          ? 'Ticket no encontrado.'
          : 'No se pudo consultar el ticket.',
      );
    }
  }

  protected async assign(): Promise<void> {
    const item = this.ticket();
    if (!item || !this.selectedTechnician() || this.assigning()) return;
    this.assignmentError.set('');
    this.assignmentSuccess.set('');
    this.assigning.set(true);
    try {
      const updated = await firstValueFrom(
        this.api.assign(item.id, this.selectedTechnician(), item.version, crypto.randomUUID()),
      );
      this.ticket.set(updated);
      this.assignmentSuccess.set('Asignación guardada.');
    } catch (failure: unknown) {
      const status = failure instanceof HttpErrorResponse ? failure.status : 0;
      this.assignmentError.set(
        status === 409
          ? 'El ticket cambió o ya no permite asignaciones. Recarga la página.'
          : status === 422
            ? 'El usuario seleccionado ya no es un técnico activo.'
            : 'No se pudo guardar la asignación.',
      );
    } finally {
      this.assigning.set(false);
    }
  }

  protected async changePriority(): Promise<void> {
    const item = this.ticket();
    const reason = this.priorityReason().trim();
    if (!item || !this.isAdmin() || item.status === 'CLOSED' || this.prioritySaving()
      || this.selectedPriority() === item.priority || !reason) return;
    this.priorityError.set('');
    this.prioritySuccess.set('');
    this.prioritySaving.set(true);
    try {
      const updated = await firstValueFrom(this.api.changePriority(
        item.id, this.selectedPriority(), reason, item.version, crypto.randomUUID(),
      ));
      this.ticket.set(updated);
      this.selectedPriority.set(updated.priority);
      this.priorityReason.set('');
      this.prioritySuccess.set('Prioridad actualizada. Los plazos SLA originales se conservan.');
    } catch (failure: unknown) {
      const status = failure instanceof HttpErrorResponse ? failure.status : 0;
      this.priorityError.set(status === 409
        ? 'El ticket cambió o está cerrado. Recarga la página.'
        : status === 403 ? 'No tienes permiso para cambiar la prioridad.'
          : status === 400 ? 'Indica una prioridad y un motivo válido.'
            : 'No se pudo cambiar la prioridad.');
    } finally {
      this.prioritySaving.set(false);
    }
  }

  protected async transition(newStatus: TicketStatus): Promise<void> {
    const item = this.ticket();
    if (
      !item ||
      this.transitioning() ||
      !this.transitionActions().some((action) => action.status === newStatus)
    ) {
      return;
    }
    this.transitionError.set('');
    this.transitionSuccess.set('');
    this.transitioning.set(true);
    try {
      const updated = await firstValueFrom(
        this.api.transition(
          item.id,
          newStatus,
          this.transitionReason().trim() || null,
          item.version,
          crypto.randomUUID(),
        ),
      );
      this.ticket.set(updated);
      this.transitionReason.set('');
      this.transitionSuccess.set('Estado actualizado.');
    } catch (failure: unknown) {
      const status = failure instanceof HttpErrorResponse ? failure.status : 0;
      this.transitionError.set(
        status === 409
          ? 'El estado del ticket cambió. Recarga la página.'
          : status === 403
            ? 'No tienes permiso para cambiar este ticket.'
            : 'No se pudo cambiar el estado.',
      );
    } finally {
      this.transitioning.set(false);
    }
  }

  protected canWriteInternal(): boolean {
    const item = this.ticket();
    const session = this.auth.session();
    if (!item || !session) return false;
    return (
      session.roles.includes('ADMIN') ||
      (session.roles.includes('TECNICO') && session.userId === item.assigneeId)
    );
  }

  protected canComment(): boolean {
    const item = this.ticket();
    const session = this.auth.session();
    if (!item || !session) return false;
    return (
      this.canWriteInternal() ||
      (session.roles.includes('EMPLEADO') && session.userId === item.requesterId)
    );
  }

  protected async addComment(): Promise<void> {
    const item = this.ticket();
    const body = this.commentBody().trim();
    if (
      !item ||
      !this.canComment() ||
      item.status === 'CLOSED' ||
      !body ||
      body.length > 5000 ||
      this.commentSaving()
    )
      return;
    this.commentError.set('');
    this.commentSuccess.set('');
    this.commentSaving.set(true);
    try {
      const visibility = this.canWriteInternal() ? this.commentVisibility() : 'PUBLIC';
      await firstValueFrom(this.api.addComment(item.id, body, visibility, crypto.randomUUID()));
      this.ticket.set(await firstValueFrom(this.api.get(item.id)));
      this.commentBody.set('');
      this.commentSuccess.set('Comentario guardado.');
    } catch (failure: unknown) {
      const status = failure instanceof HttpErrorResponse ? failure.status : 0;
      this.commentError.set(
        status === 409
          ? 'El ticket está cerrado o la solicitud ya se usó.'
          : status === 403
            ? 'No tienes permiso para esta nota.'
            : 'No se pudo guardar el comentario.',
      );
    } finally {
      this.commentSaving.set(false);
    }
  }

  protected selectAttachment(file: File | null): void {
    this.attachmentFile.set(file);
    this.attachmentError.set('');
  }

  protected async uploadAttachment(): Promise<void> {
    const item = this.ticket();
    const file = this.attachmentFile();
    if (!item || !file || this.attachmentSaving()) return;
    if (!['image/png', 'image/jpeg', 'application/pdf'].includes(file.type)
      || file.size < 1 || file.size > 10 * 1024 * 1024 || item.attachments.length >= 5) {
      this.attachmentError.set('Tipo, tamaño o cantidad de archivos no permitido.');
      return;
    }
    this.attachmentSaving.set(true);
    this.attachmentError.set('');
    this.attachmentSuccess.set('');
    this.uploadProgress.set(0);
    try {
      let attachmentId = '';
      for (let attempt = 0; attempt < 2; attempt++) {
        const signed = await firstValueFrom(this.api.presignAttachment(item.id, file));
        attachmentId = signed.attachmentId;
        try {
          await lastValueFrom(this.api.uploadAttachment(signed.uploadUrl, file, signed.uploadHeaders)
            .pipe(tap(event => {
              if (event.type === HttpEventType.UploadProgress && event.total) {
                this.uploadProgress.set(Math.round(100 * event.loaded / event.total));
              }
            })));
          break;
        } catch (failure) {
          if (!(failure instanceof HttpErrorResponse) || failure.status !== 403 || attempt === 1) {
            throw failure;
          }
        }
      }
      await firstValueFrom(this.api.completeAttachment(item.id, attachmentId));
      this.ticket.set(await firstValueFrom(this.api.get(item.id)));
      this.attachmentFile.set(null);
      this.attachmentSuccess.set('Adjunto guardado. La miniatura puede aparecer después.');
    } catch (failure) {
      const status = failure instanceof HttpErrorResponse ? failure.status : 0;
      this.attachmentError.set(status === 422
        ? 'Tipo, tamaño o cantidad de archivos no permitido.'
        : status === 409 ? 'La subida expiró o quedó incompleta. Vuelve a intentarlo.'
          : 'No se pudo subir el adjunto.');
    } finally {
      this.attachmentSaving.set(false);
    }
  }

  protected async refreshAttachments(): Promise<void> {
    const item = this.ticket();
    if (!item) return;
    try {
      this.ticket.set(await firstValueFrom(this.api.get(item.id)));
      this.attachmentError.set('');
    } catch {
      this.attachmentError.set('No se pudieron actualizar los adjuntos.');
    }
  }

  protected async downloadAttachment(attachmentId: string): Promise<void> {
    const item = this.ticket();
    if (!item) return;
    try {
      const signed = await firstValueFrom(this.api.attachmentDownloadUrl(item.id, attachmentId));
      const link = document.createElement('a');
      link.href = signed.downloadUrl;
      link.rel = 'noopener';
      link.target = '_blank';
      link.click();
      this.attachmentError.set('');
    } catch {
      this.attachmentError.set('No se pudo obtener la descarga del adjunto.');
    }
  }
}
