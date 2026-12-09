import { Component, inject, input, signal } from '@angular/core';
import { toApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth/auth.service';
import { PhotoService, checkPhoto } from '../../core/photo.service';

/**
 * US20 : photo de profil de l'utilisateur connecté (client ou prestataire).
 * La photo est vérifiée ici (type, taille) puis par le serveur, et s'affiche ensuite partout :
 * menu du profil, et fiche publique pour un prestataire.
 */
@Component({
  selector: 'app-profile-photo',
  standalone: true,
  templateUrl: './profile-photo.component.html',
  styleUrl: './profile-photo.component.scss',
})
export class ProfilePhotoComponent {
  private readonly api = inject(PhotoService);
  protected readonly auth = inject(AuthService);

  /** Initiales affichées tant qu'il n'y a pas de photo. */
  readonly initials = input('NU');

  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly info = signal<string | null>(null);

  onFile(event: Event): void {
    const field = event.target as HTMLInputElement;
    const file = field.files?.[0];
    field.value = ''; // permet de rechoisir le même fichier après une erreur
    if (!file) {
      return;
    }
    const problem = checkPhoto(file);
    this.info.set(null);
    this.error.set(problem);
    if (problem) {
      return;
    }
    this.busy.set(true);
    this.api.upload(file).subscribe({
      next: ({ photoUrl }) => {
        this.auth.setPhotoUrl(photoUrl);
        this.info.set('Photo enregistrée.');
        this.busy.set(false);
      },
      error: (e) => {
        this.error.set(toApiError(e).message);
        this.busy.set(false);
      },
    });
  }

  remove(): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.remove().subscribe({
      next: () => {
        this.auth.setPhotoUrl(null);
        this.info.set('Photo retirée.');
        this.busy.set(false);
      },
      error: (e) => {
        this.error.set(toApiError(e).message);
        this.busy.set(false);
      },
    });
  }
}
