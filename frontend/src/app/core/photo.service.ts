import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Mêmes règles que PhotoService.java (le serveur vérifie à nouveau, à partir du contenu du fichier). */
export const PHOTO_MAX_BYTES = 2 * 1024 * 1024;
export const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];

/** Message d'erreur si le fichier choisi n'est pas une photo valide, sinon null (US20, critère 1). */
export function checkPhoto(file: File): string | null {
  if (!PHOTO_TYPES.includes(file.type)) {
    return 'Format non accepté : choisissez une image JPEG, PNG ou WebP.';
  }
  if (file.size > PHOTO_MAX_BYTES) {
    return 'La photo ne doit pas dépasser 2 Mo.';
  }
  return null;
}

/** US20 : photo de profil de l'utilisateur connecté. */
@Injectable({ providedIn: 'root' })
export class PhotoService {
  private readonly http = inject(HttpClient);

  upload(file: File): Observable<{ photoUrl: string }> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<{ photoUrl: string }>('/api/me/photo', form);
  }

  remove(): Observable<void> {
    return this.http.delete<void>('/api/me/photo');
  }
}
