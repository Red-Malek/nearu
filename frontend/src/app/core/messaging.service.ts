import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Un message (MessagingService.MessageView). */
export interface MessageView {
  id: string;
  /** Vrai si c'est moi qui l'ai écrit (affiché à droite). */
  mine: boolean;
  senderName: string;
  body: string;
  sentAt: string;
}

/** La conversation d'une demande (MessagingService.ConversationThread). */
export interface ConversationThread {
  requestId: string;
  title: string;
  otherName: string;
  messages: MessageView[];
}

/** Une ligne de « Mes messages » (MessagingService.ConversationSummary). */
export interface ConversationSummary {
  requestId: string;
  title: string;
  otherName: string;
  lastMessage: string | null;
  lastMessageAt: string | null;
  unread: number;
}

/** US19 : messagerie entre le client et le prestataire d'une demande. */
@Injectable({ providedIn: 'root' })
export class MessagingService {
  private readonly http = inject(HttpClient);

  conversations(): Observable<ConversationSummary[]> {
    return this.http.get<ConversationSummary[]>('/api/conversations');
  }

  thread(requestId: string): Observable<ConversationThread> {
    return this.http.get<ConversationThread>(`/api/conversations/${requestId}`);
  }

  send(requestId: string, body: string): Observable<ConversationThread> {
    return this.http.post<ConversationThread>(`/api/conversations/${requestId}/messages`, { body });
  }
}
