import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { toApiError } from '../../core/api-error';
import { ConversationSummary, MessagingService } from '../../core/messaging.service';
import { formatDay } from '../my-requests/format';

/** US19 : « Mes messages », une conversation par demande, la plus récente en premier. */
@Component({
  selector: 'app-messages-page',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './messages.page.html',
  styleUrls: ['../my-requests/my-requests.scss', './messages.page.scss'],
})
export class MessagesPage implements OnInit {
  private readonly api = inject(MessagingService);

  readonly state = signal<'loading' | 'ready' | 'error'>('loading');
  readonly error = signal<string | null>(null);
  readonly conversations = signal<ConversationSummary[]>([]);
  readonly day = formatDay;

  ngOnInit(): void {
    this.api.conversations().subscribe({
      next: (list) => {
        this.conversations.set(list);
        this.state.set('ready');
      },
      error: (e) => {
        this.error.set(toApiError(e).message);
        this.state.set('error');
      },
    });
  }
}
