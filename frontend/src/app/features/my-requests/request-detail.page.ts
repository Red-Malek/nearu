import { Component, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { toApiError } from '../../core/api-error';
import { MyRequestDetail, MyRequestsService, statusTone } from '../../core/my-requests.service';
import { formatDateTime, formatDuration, formatLocalDate, formatTnd } from './format';

/** Notes possibles, toujours écrites en toutes lettres (pas seulement des étoiles). */
const RATINGS = [
  { value: 5, label: '5/5 · Excellent' },
  { value: 4, label: '4/5 · Très bien' },
  { value: 3, label: '3/5 · Correct' },
  { value: 2, label: '2/5 · Décevant' },
  { value: 1, label: '1/5 · Très mauvais' },
];

/**
 * Détail d'une demande (US10, critère 2 : les devis reçus s'affichent) et décision sur le devis (US09).
 * La décision demande une confirmation, car elle est définitive.
 */
@Component({
  selector: 'app-request-detail-page',
  standalone: true,
  imports: [RouterLink, FormsModule],
  templateUrl: './request-detail.page.html',
  styleUrls: ['./my-requests.scss', './request-detail.page.scss'],
})
export class RequestDetailPage implements OnInit {
  private readonly api = inject(MyRequestsService);

  /** Paramètre de route :id (withComponentInputBinding). */
  readonly id = input.required<string>();

  readonly state = signal<'loading' | 'ready' | 'error'>('loading');
  readonly error = signal<string | null>(null);
  readonly request = signal<MyRequestDetail | null>(null);
  /** Décision en attente de confirmation. */
  readonly confirming = signal<{ quoteId: string; decision: 'accept' | 'reject' } | null>(null);
  readonly deciding = signal(false);
  readonly decisionError = signal<string | null>(null);
  readonly decisionDone = signal<string | null>(null);
  /** US11 : réponse au créneau proposé. */
  readonly appointmentBusy = signal(false);
  readonly appointmentError = signal<string | null>(null);
  readonly appointmentDone = signal<string | null>(null);

  /** US13 : formulaire d'avis. */
  readonly ratings = RATINGS;
  reviewRating: number | null = null;
  reviewComment = '';
  readonly reviewBusy = signal(false);
  readonly reviewError = signal<string | null>(null);
  readonly reviewDone = signal<string | null>(null);

  /** US15 : annulation de la demande. */
  readonly cancelOpen = signal(false);
  cancelReason = '';
  readonly cancelBusy = signal(false);
  readonly cancelError = signal<string | null>(null);
  readonly cancelDone = signal<string | null>(null);

  readonly tone = statusTone;
  readonly tnd = formatTnd;
  readonly dateTime = formatDateTime;
  readonly localDate = formatLocalDate;
  readonly duration = formatDuration;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.state.set('loading');
    this.api.get(this.id()).subscribe({
      next: (r) => {
        this.request.set(r);
        this.state.set('ready');
      },
      error: (e) => {
        this.error.set(toApiError(e).message);
        this.state.set('error');
      },
    });
  }

  /** US11 : confirme ou refuse le créneau proposé, puis recharge la demande pour afficher le nouveau statut. */
  answerAppointment(answer: 'confirm' | 'decline'): void {
    if (this.appointmentBusy()) return;
    this.appointmentBusy.set(true);
    this.appointmentError.set(null);
    this.appointmentDone.set(null);
    const call =
      answer === 'confirm'
        ? this.api.confirmAppointment(this.id())
        : this.api.declineAppointment(this.id());
    call.subscribe({
      next: () => {
        this.appointmentBusy.set(false);
        this.appointmentDone.set(
          answer === 'confirm'
            ? 'Rendez-vous confirmé. Le prestataire est informé.'
            : 'Créneau refusé. Le prestataire va vous proposer une autre date.',
        );
        this.api.get(this.id()).subscribe({ next: (r) => this.request.set(r) });
      },
      error: (e) => {
        this.appointmentBusy.set(false);
        this.appointmentError.set(toApiError(e).message);
        this.api.get(this.id()).subscribe({ next: (r) => this.request.set(r) });
      },
    });
  }

  /** US13 : envoie l'avis, puis recharge la demande pour l'afficher en lecture seule. */
  sendReview(): void {
    if (this.reviewBusy()) return;
    if (this.reviewRating === null) {
      this.reviewError.set('Choisissez une note de 1 à 5.');
      return;
    }
    if (!this.reviewComment.trim()) {
      this.reviewError.set('Le commentaire est obligatoire.');
      return;
    }
    this.reviewBusy.set(true);
    this.reviewError.set(null);
    this.api.createReview(this.id(), this.reviewRating, this.reviewComment.trim()).subscribe({
      next: () => {
        this.reviewBusy.set(false);
        this.reviewDone.set('Merci ! Votre avis est publié sur le profil du prestataire.');
        this.api.get(this.id()).subscribe({ next: (r) => this.request.set(r) });
      },
      error: (e) => {
        this.reviewBusy.set(false);
        this.reviewError.set(toApiError(e).message);
      },
    });
  }

  /** US15 : annule la demande après confirmation, puis la recharge pour afficher « Annulée ». */
  sendCancel(): void {
    if (this.cancelBusy()) return;
    this.cancelBusy.set(true);
    this.cancelError.set(null);
    this.api.cancelRequest(this.id(), this.cancelReason.trim()).subscribe({
      next: () => {
        this.cancelBusy.set(false);
        this.cancelOpen.set(false);
        this.cancelDone.set('Votre demande est annulée. Le prestataire le verra sur sa page.');
        this.api.get(this.id()).subscribe({ next: (r) => this.request.set(r) });
      },
      error: (e) => {
        this.cancelBusy.set(false);
        this.cancelError.set(toApiError(e).message);
        this.api.get(this.id()).subscribe({ next: (r) => this.request.set(r) });
      },
    });
  }

  ratingLabel(value: number): string {
    return RATINGS.find((r) => r.value === value)?.label ?? `${value}/5`;
  }

  ask(quoteId: string, decision: 'accept' | 'reject'): void {
    this.decisionError.set(null);
    this.decisionDone.set(null);
    this.confirming.set({ quoteId, decision });
  }

  cancel(): void {
    this.confirming.set(null);
  }

  confirm(): void {
    const pending = this.confirming();
    if (!pending || this.deciding()) return;
    const { quoteId, decision } = pending;
    this.deciding.set(true);
    this.decisionError.set(null);
    const call: Observable<MyRequestDetail> =
      decision === 'accept'
        ? this.api.acceptQuote(this.id(), quoteId)
        : this.api.rejectQuote(this.id(), quoteId);
    call.subscribe({
      next: (r) => {
        this.request.set(r);
        this.deciding.set(false);
        this.confirming.set(null);
        this.decisionDone.set(
          decision === 'accept'
            ? `Devis accepté. ${r.professionalName} est informé de votre décision.`
            : `Devis refusé. ${r.professionalName} est informé de votre décision.`,
        );
      },
      error: (e) => {
        this.deciding.set(false);
        this.confirming.set(null);
        this.decisionError.set(toApiError(e).message);
        // Recharge : le devis a pu changer entre-temps (expiré, déjà traité…)
        this.api.get(this.id()).subscribe({ next: (r) => this.request.set(r) });
      },
    });
  }
}
