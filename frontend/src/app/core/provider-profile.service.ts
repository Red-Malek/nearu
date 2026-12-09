import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Avis publié, affiché sur le profil (PublicReview.java, US14). L'auteur est réduit à « Prénom N. ». */
export interface PublicReview {
  rating: number;
  comment: string;
  author: string;
  createdAt: string;
}

export interface ProviderProfile {
  id: string;
  name: string;
  bio: string | null;
  city: string | null;
  serviceRadiusKm: number;
  services: string[];
  /** US14 : moyenne des avis publiés (0 s'il n'y en a pas) et leur nombre. */
  avgRating: number;
  reviewCount: number;
  /** Avis publiés, du plus récent au plus ancien. */
  reviews: PublicReview[];
  /** US20 : photo de profil, ou null. */
  photoUrl: string | null;
}

@Injectable({ providedIn: 'root' })
export class ProviderProfileService {
  private readonly http = inject(HttpClient);

  /** Answers 404 when the provider does not exist or is not active. */
  get(id: string): Observable<ProviderProfile> {
    return this.http.get<ProviderProfile>(`/api/providers/${encodeURIComponent(id)}`);
  }
}
