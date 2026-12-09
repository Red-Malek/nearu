import { Component, DestroyRef, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { toApiError } from '../../core/api-error';
import { ConversationThread, MessagingService } from '../../core/messaging.service';

/** Nouveaux messages de l'autre personne : la page se met à jour toute seule (simple, sans WebSocket). */
const REFRESH_MS = 10_000;

/** US19 : conversation d'une demande, entre son client et son prestataire. L'historique est conservé. */
@Component({
  selector: 'app-conversation-page',
  standalone: true,
  imports: [FormsModule, RouterLink],
  templateUrl: './conversation.page.html',
  styleUrls: ['../my-requests/my-requests.scss', './conversation.page.scss'],
})
export class ConversationPage implements OnInit {
  private readonly api = inject(MessagingService);

  /** Id de la demande, lu dans l'URL /messages/:id. */
  readonly id = input.required<string>();

  readonly thread = signal<ConversationThread | null>(null);
  readonly error = signal<string | null>(null);
  readonly sending = signal(false);
  draft = '';

  constructor() {
    const timer = setInterval(() => this.load(), REFRESH_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.thread(this.id()).subscribe({
      next: (t) => {
        this.thread.set(t);
        this.error.set(null);
      },
      error: (e) => this.error.set(toApiError(e).message),
    });
  }

  send(): void {
    const body = this.draft.trim();
    if (!body) {
      return;
    }
    this.sending.set(true);
    this.api.send(this.id(), body).subscribe({
      next: (t) => {
        this.thread.set(t);
        this.draft = '';
        this.sending.set(false);
        this.error.set(null);
      },
      error: (e) => {
        this.error.set(toApiError(e).message);
        this.sending.set(false);
      },
    });
  }

  time(iso: string): string {
    return new Date(iso).toLocaleString('fr-FR', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' });
  }
}
