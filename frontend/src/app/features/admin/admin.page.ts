import { Component, OnInit, inject, signal } from '@angular/core';
import { Observable } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { toApiError } from '../../core/api-error';
import { AdminCategory, AdminReview, AdminService } from '../../core/admin.service';
import { formatDay } from '../my-requests/format';

/**
 * US17 : espace administrateur. Deux onglets : les catégories (ajout, renommage, masquage)
 * et la modération des avis (masquer un avis inapproprié, ou le réafficher).
 */
@Component({
  selector: 'app-admin-page',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './admin.page.html',
  styleUrls: ['../my-requests/my-requests.scss', './admin.page.scss'],
})
export class AdminPage implements OnInit {
  private readonly api = inject(AdminService);

  readonly tab = signal<'categories' | 'reviews'>('categories');
  readonly categories = signal<AdminCategory[]>([]);
  readonly reviews = signal<AdminReview[]>([]);
  readonly error = signal<string | null>(null);
  readonly info = signal<string | null>(null);
  readonly busy = signal(false);

  /** Champ « Nouvelle catégorie ». */
  newName = '';
  /** Catégorie en cours de renommage, et son nouveau nom. */
  readonly editingId = signal<string | null>(null);
  editName = '';

  readonly day = formatDay;

  ngOnInit(): void {
    this.loadCategories();
    this.loadReviews();
  }

  loadCategories(): void {
    this.api.categories().subscribe({
      next: (list) => this.categories.set(list),
      error: (e) => this.error.set(toApiError(e).message),
    });
  }

  loadReviews(): void {
    this.api.reviews().subscribe({
      next: (list) => this.reviews.set(list),
      error: (e) => this.error.set(toApiError(e).message),
    });
  }

  addCategory(): void {
    this.run(this.api.createCategory(this.newName), (c) => {
      this.newName = '';
      this.info.set(`Catégorie « ${c.name} » ajoutée.`);
      this.loadCategories();
    });
  }

  startRename(c: AdminCategory): void {
    this.editingId.set(c.id);
    this.editName = c.name;
  }

  saveRename(c: AdminCategory): void {
    this.run(this.api.updateCategory(c.id, { name: this.editName }), (updated) => {
      this.editingId.set(null);
      this.info.set(`Catégorie renommée en « ${updated.name} ».`);
      this.loadCategories();
    });
  }

  toggleCategory(c: AdminCategory): void {
    this.run(this.api.updateCategory(c.id, { active: !c.active }), (updated) => {
      this.info.set(updated.active
        ? `« ${updated.name} » est de nouveau proposée aux clients.`
        : `« ${updated.name} » n’est plus proposée aux clients.`);
      this.loadCategories();
    });
  }

  toggleReview(r: AdminReview): void {
    this.run(this.api.setReviewHidden(r.id, !r.hidden), () => {
      this.info.set(r.hidden ? 'L’avis est de nouveau public.' : 'L’avis est masqué : il n’apparaît plus sur le profil.');
      this.loadReviews();
    });
  }

  stars(rating: number): string {
    return `${rating}/5`;
  }

  /** Lance un appel, affiche l'erreur du serveur en cas d'échec. */
  private run<T>(call: Observable<T>, done: (value: T) => void): void {
    this.busy.set(true);
    this.error.set(null);
    this.info.set(null);
    call.subscribe({
      next: (value) => {
        this.busy.set(false);
        done(value);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(toApiError(e).message);
      },
    });
  }
}
