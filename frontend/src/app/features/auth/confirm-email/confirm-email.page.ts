import { Component, OnInit, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ROLE_HOME } from '../../../core/auth/auth.models';
import { AuthService } from '../../../core/auth/auth.service';
import { AuthShellComponent } from '../auth-shell/auth-shell.component';

/**
 * US01: page opened from the verification link received by email.
 * Supabase has already read the token in the URL; if it is valid the user is signed in,
 * we load (or create) their profile and show a success message. Otherwise we show the
 * reason and let them ask for a new link.
 */
@Component({
  selector: 'app-confirm-email-page',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, AuthShellComponent],
  templateUrl: './confirm-email.page.html',
  styleUrls: ['../auth-form.scss'],
})
export class ConfirmEmailPage implements OnInit {
  protected readonly auth = inject(AuthService);

  /** 'checking' → reading the link; 'success' → email confirmed; 'error' → invalid or expired link. */
  readonly state = signal<'checking' | 'success' | 'error'>('checking');
  readonly errorMessage = signal<string | null>(null);
  /** Page to go to after a successful confirmation (depends on the role). */
  readonly homeUrl = signal('/');
  readonly resendState = signal<'idle' | 'sending' | 'sent'>('idle');

  readonly form = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
  });

  async ngOnInit(): Promise<void> {
    const user = await this.auth.ensureCurrentUser();
    if (this.auth.linkError) {
      this.fail(this.auth.linkError);
    } else if (user) {
      this.homeUrl.set(ROLE_HOME[user.role]);
      this.state.set('success');
    } else {
      this.fail(
        this.auth.sessionProblem() ??
          'Ce lien de vérification est invalide ou a expiré. Demandez un nouvel e-mail ci-dessous.',
      );
    }
  }

  get showEmailError(): boolean {
    const c = this.form.controls.email;
    return c.invalid && (c.touched || c.dirty);
  }

  async resend(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.resendState.set('sending');
    const result = await this.auth.resendConfirmationEmail(this.form.getRawValue().email);
    if (result.ok) {
      this.resendState.set('sent');
    } else {
      this.resendState.set('idle');
      this.errorMessage.set(result.message);
    }
  }

  private fail(message: string): void {
    this.errorMessage.set(message);
    this.state.set('error');
  }
}
