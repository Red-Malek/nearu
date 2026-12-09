import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Catégorie vue par l'administrateur, active ou non (AdminService.AdminCategory). */
export interface AdminCategory {
  id: string;
  slug: string;
  name: string;
  active: boolean;
}

/** Avis à modérer (AdminService.AdminReview). */
export interface AdminReview {
  id: string;
  professionalName: string;
  author: string;
  rating: number;
  comment: string | null;
  hidden: boolean;
  /** « Publié » ou « Masqué », écrit en toutes lettres. */
  statusLabel: string;
  createdAt: string;
}

/** US17 : appels /api/admin/** (réservés au rôle ADMIN côté serveur). */
@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly http = inject(HttpClient);

  categories(): Observable<AdminCategory[]> {
    return this.http.get<AdminCategory[]>('/api/admin/categories');
  }

  createCategory(name: string): Observable<AdminCategory> {
    return this.http.post<AdminCategory>('/api/admin/categories', { name });
  }

  updateCategory(id: string, change: { name?: string; active?: boolean }): Observable<AdminCategory> {
    return this.http.patch<AdminCategory>(`/api/admin/categories/${id}`, change);
  }

  reviews(): Observable<AdminReview[]> {
    return this.http.get<AdminReview[]>('/api/admin/reviews');
  }

  setReviewHidden(id: string, hidden: boolean): Observable<void> {
    return this.http.patch<void>(`/api/admin/reviews/${id}/visibility`, { hidden });
  }
}
