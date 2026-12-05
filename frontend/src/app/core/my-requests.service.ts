import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Statuts d'une demande (ServiceRequestStatus.java). */
export type RequestStatus =
  | 'SUBMITTED'
  | 'ACCEPTED'
  | 'REJECTED'
  | 'QUOTED'
  | 'QUOTE_ACCEPTED'
  | 'QUOTE_REJECTED'
  | 'SCHEDULED'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'EXPIRED';

/** Une ligne de « Mes demandes » (MyRequestSummary.java). */
export interface MyRequestSummary {
  id: string;
  title: string;
  serviceName: string;
  professionalId: string;
  professionalName: string;
  status: RequestStatus;
  /** Libellé en toutes lettres (US10, critère 1). */
  statusLabel: string;
  quoteAmount: number | null;
  createdAt: string;
  updatedAt: string;
}

/** Devis reçu (QuoteView.java). */
export interface QuoteView {
  id: string;
  amount: number;
  description: string | null;
  proposedStart: string;
  estimatedDurationMinutes: number;
  validUntil: string;
  status: 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN' | 'EXPIRED' | 'CANCELLED';
  statusLabel: string;
  expired: boolean;
  /** Vrai seulement si le client peut encore accepter ou refuser. */
  canDecide: boolean;
  decidedAt: string | null;
  createdAt: string;
}

/** Rendez-vous proposé ou confirmé (AppointmentView.java, US11). */
export interface AppointmentView {
  start: string;
  end: string;
  /** Statut écrit en toutes lettres. */
  label: string;
  /** Vrai tant que le créneau est seulement proposé : le client peut le confirmer ou le refuser. */
  canRespond: boolean;
}

/** Avis laissé par le client sur un travail terminé (ReviewView.java, US13). */
export interface ReviewView {
  rating: number;
  comment: string;
  createdAt: string;
}

/** Annulation de la demande (CancellationView.java, US15). */
export interface CancellationView {
  /** Qui a annulé, en toutes lettres : « Annulée par vous » ou « Annulée par le prestataire ». */
  label: string;
  reason: string | null;
}

/** Détail d'une demande avec tous ses devis, du plus récent au plus ancien (MyRequestDetail.java). */
export interface MyRequestDetail {
  id: string;
  title: string;
  description: string;
  serviceName: string;
  timing: string;
  timingLabel: string;
  preferredDate: string | null;
  preferredTime: string | null;
  governorateName: string;
  addressLine: string;
  addressNote: string | null;
  status: RequestStatus;
  statusLabel: string;
  professionalId: string;
  professionalName: string;
  createdAt: string;
  updatedAt: string;
  quotes: QuoteView[];
  /** Rendez-vous (US11), ou null s'il n'y en a pas encore. */
  appointment: AppointmentView | null;
  /** Avis du client (US13), ou null. */
  review: ReviewView | null;
  /** US13 : travail terminé et pas encore d'avis. */
  canReview: boolean;
  /** US15 : qui a annulé et pourquoi, ou null si la demande n'est pas annulée. */
  cancellation: CancellationView | null;
  /** US15 : la demande peut encore être annulée (travail pas terminé). */
  canCancel: boolean;
}

/** Suivi des demandes (US10) et décision sur le devis (US09), client connecté. */
@Injectable({ providedIn: 'root' })
export class MyRequestsService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/service-requests/mine';

  list(): Observable<MyRequestSummary[]> {
    return this.http.get<MyRequestSummary[]>(this.url);
  }

  get(id: string): Observable<MyRequestDetail> {
    return this.http.get<MyRequestDetail>(`${this.url}/${encodeURIComponent(id)}`);
  }

  acceptQuote(requestId: string, quoteId: string): Observable<MyRequestDetail> {
    return this.http.post<MyRequestDetail>(this.quoteUrl(requestId, quoteId, 'accept'), {});
  }

  rejectQuote(requestId: string, quoteId: string): Observable<MyRequestDetail> {
    return this.http.post<MyRequestDetail>(this.quoteUrl(requestId, quoteId, 'reject'), {});
  }

  /** US11 : le client confirme le créneau proposé par le prestataire. */
  confirmAppointment(requestId: string): Observable<void> {
    return this.http.post<void>(`${this.url}/${encodeURIComponent(requestId)}/appointment/confirm`, {});
  }

  /** US11 : le client refuse le créneau ; le prestataire pourra en proposer un autre. */
  declineAppointment(requestId: string): Observable<void> {
    return this.http.post<void>(`${this.url}/${encodeURIComponent(requestId)}/appointment/decline`, {});
  }

  /** US13 : le client note le travail terminé (1 à 5) et laisse un commentaire. */
  createReview(requestId: string, rating: number, comment: string): Observable<void> {
    return this.http.post<void>(`${this.url}/${encodeURIComponent(requestId)}/review`, { rating, comment });
  }

  /** US15 : le client annule sa demande (motif facultatif). */
  cancelRequest(requestId: string, reason: string): Observable<void> {
    return this.http.post<void>(`${this.url}/${encodeURIComponent(requestId)}/cancel`, { reason });
  }

  private quoteUrl(requestId: string, quoteId: string, decision: 'accept' | 'reject'): string {
    return `${this.url}/${encodeURIComponent(requestId)}/quotes/${encodeURIComponent(quoteId)}/${decision}`;
  }
}

/** Ton de la pastille de statut ; le libellé reste toujours écrit en toutes lettres. */
export function statusTone(status: RequestStatus): 'wait' | 'action' | 'ok' | 'ko' | 'neutral' {
  switch (status) {
    case 'SUBMITTED':
    case 'ACCEPTED':
      return 'wait';
    case 'QUOTED':
      return 'action';
    case 'QUOTE_ACCEPTED':
    case 'SCHEDULED':
    case 'COMPLETED':
      return 'ok';
    case 'REJECTED':
    case 'QUOTE_REJECTED':
    case 'CANCELLED':
    case 'EXPIRED':
      return 'ko';
    default:
      return 'neutral';
  }
}
