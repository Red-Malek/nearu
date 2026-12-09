
import { Component, OnInit, inject, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ServiceRequestService,
  ReceivedRequest,
  CreateQuote
} from '../../../../core/service-request.service';
import { toApiError } from '../../../../core/api-error';

@Component({
  selector: 'app-merchant-requests',
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './merchant-requests.html',
  styleUrl: './merchant-requests.css',
})
export class MerchantRequests implements OnInit {

  private readonly cdr = inject(ChangeDetectorRef);
  private readonly requestService = inject(ServiceRequestService);

  requests: ReceivedRequest[] = [];
  loading = true;
  errorMessage = '';
  selectedRequestId: string | null = null;

quoteAmount: number | null = null;
proposedStart = '';
estimatedDurationMinutes: number | null = null;
validUntil = '';

quoteLoading = false;
quoteError = '';
quoteSuccess = '';

  /** US11 / US12 : formulaire de rendez-vous ouvert pour cette demande, et messages. */
  appointmentRequestId: string | null = null;
  appointmentStart = '';
  appointmentLoading = false;
  appointmentError = '';
  appointmentSuccess = '';

  /** US15 : annulation d'une demande. */
  cancelRequestId: string | null = null;
  cancelReason = '';
  cancelLoading = false;
  cancelError = '';
  cancelSuccess = '';

  ngOnInit(): void {
    this.loadRequests();
  }

  loadRequests(): void {
    this.loading = true;
    this.errorMessage = '';

    this.requestService.getReceivedRequests().subscribe({
      next: (data) => {
        this.requests = data;
        this.loading = false;
        this.cdr.markForCheck();
      },
      error: (error) => {
        console.error('Erreur lors du chargement :', error);
        this.errorMessage = 'Impossible de charger les demandes.';
        this.loading = false;
        this.cdr.markForCheck();
      }
    });
  }
  openQuoteForm(requestId: string): void {
  this.selectedRequestId = requestId;

  this.quoteAmount = null;
  this.proposedStart = '';
  this.estimatedDurationMinutes = null;
  this.validUntil = '';

  this.quoteError = '';
  this.quoteSuccess = '';
}
submitQuote(): void {
  if (
    !this.selectedRequestId ||
    this.quoteAmount === null ||
    this.estimatedDurationMinutes === null ||
    !this.proposedStart ||
    !this.validUntil
  ) {
    this.quoteError = 'Veuillez remplir tous les champs.';
    return;
  }

  const startDate = new Date(this.proposedStart);
  const expirationDate = new Date(this.validUntil);

  if (startDate <= new Date()) {
    this.quoteError = 'La date de début doit être dans le futur.';
    return;
  }

  if (expirationDate <= startDate) {
    this.quoteError = 'La validité doit dépasser la date de début proposée.';
    return;
  }

  const quote: CreateQuote = {
    amount: this.quoteAmount,
    proposedStart: startDate.toISOString(),
    estimatedDurationMinutes: this.estimatedDurationMinutes,
    validUntil: expirationDate.toISOString()
  };

  this.quoteLoading = true;
  this.quoteError = '';

  this.requestService.createQuote(this.selectedRequestId, quote).subscribe({
    next: () => {
      this.quoteLoading = false;
      this.quoteSuccess = 'Votre devis a été envoyé avec succès.';
      this.selectedRequestId = null;
      // Reload so the request shows « Devis envoyé » right away (avoids sending the quote twice)
      this.loadRequests();
      this.cdr.markForCheck();
    },
    error: (error) => {
      console.error('Erreur lors de l’envoi du devis :', error);
      this.quoteLoading = false;
      // Shows the backend message (e.g. email not confirmed yet)
      this.quoteError = toApiError(error).message;
      this.cdr.markForCheck();
    }
  });
}
  /** Ouvre le formulaire, prérempli avec le créneau déjà proposé ou la date écrite dans le devis. */
  openAppointmentForm(request: ReceivedRequest): void {
    this.appointmentRequestId = request.id;
    this.appointmentStart = toLocalInput(request.appointmentStart ?? request.acceptedQuoteStart);
    this.appointmentError = '';
    this.appointmentSuccess = '';
  }

  submitAppointment(): void {
    if (!this.appointmentRequestId || !this.appointmentStart) {
      this.appointmentError = 'Choisissez une date et une heure.';
      return;
    }
    const start = new Date(this.appointmentStart);
    if (start <= new Date()) {
      this.appointmentError = 'La date du rendez-vous doit être dans le futur.';
      return;
    }
    this.appointmentLoading = true;
    this.appointmentError = '';
    this.requestService.proposeAppointment(this.appointmentRequestId, start.toISOString()).subscribe({
      next: () => {
        this.appointmentLoading = false;
        this.appointmentRequestId = null;
        this.appointmentSuccess = 'Créneau envoyé : le client doit maintenant le confirmer.';
        this.loadRequests();
      },
      error: (error) => {
        this.appointmentLoading = false;
        this.appointmentError = toApiError(error).message;
        this.cdr.markForCheck();
      },
    });
  }

  /** US12 : action définitive, donc demandée avec une confirmation. */
  completeRequest(request: ReceivedRequest): void {
    if (!confirm(`Confirmez-vous que le travail « ${request.title} » est terminé ? Cette action est définitive.`)) {
      return;
    }
    this.appointmentError = '';
    this.appointmentSuccess = '';
    this.requestService.completeRequest(request.id).subscribe({
      next: () => {
        this.appointmentSuccess = 'Travail marqué comme terminé.';
        this.loadRequests();
      },
      error: (error) => {
        this.appointmentError = toApiError(error).message;
        this.cdr.markForCheck();
      },
    });
  }

  /** US15 : ouvre la confirmation d'annulation (motif facultatif). */
  openCancelForm(requestId: string): void {
    this.cancelRequestId = requestId;
    this.cancelReason = '';
    this.cancelError = '';
    this.cancelSuccess = '';
  }

  submitCancel(): void {
    if (!this.cancelRequestId || this.cancelLoading) {
      return;
    }
    this.cancelLoading = true;
    this.cancelError = '';
    this.requestService.cancelRequest(this.cancelRequestId, this.cancelReason.trim()).subscribe({
      next: () => {
        this.cancelLoading = false;
        this.cancelRequestId = null;
        this.cancelSuccess = 'Demande annulée. Le client le verra sur sa page.';
        this.loadRequests();
      },
      error: (error) => {
        this.cancelLoading = false;
        this.cancelError = toApiError(error).message;
        this.cdr.markForCheck();
      },
    });
  }

  rejectRequest(requestId: string): void {
  const confirmed = confirm('Voulez-vous vraiment refuser cette demande ?');

  if (!confirmed) {
    return;
  }

  this.requestService.rejectRequest(requestId).subscribe({
    next: () => {
      this.requests = this.requests.filter(
        request => request.id !== requestId
      );
      this.cdr.markForCheck();
    },
    error: (error) => {
      console.error('Erreur lors du refus :', error);
      this.errorMessage = 'Impossible de refuser cette demande.';
      this.cdr.markForCheck();
    }
  });
}
}

/** ISO date from the API -> value for <input type="datetime-local"> (local time, minutes precision). */
function toLocalInput(iso: string | null): string {
  if (!iso) return '';
  const date = new Date(iso);
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 16);
}
