import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ProfilePage } from './profile.page';

describe('ProfilePage', () => {
  let http: HttpTestingController;

  async function render(id = 'abc-123') {
    TestBed.configureTestingModule({
      imports: [ProfilePage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id })) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ProfilePage);
    await fixture.whenStable();
    return fixture;
  }

  const text = (fixture: { nativeElement: unknown }) => (fixture.nativeElement as HTMLElement).textContent ?? '';

  it('shows name, métiers, zone d’intervention, description and the request button', async () => {
    const fixture = await render();
    http.expectOne('/api/providers/abc-123').flush({
      id: 'abc-123',
      name: 'Ahmed Trabelsi',
      bio: 'Installation électrique et dépannage.',
      city: 'Ariana',
      serviceRadiusKm: 15,
      services: ['Électricité', 'Plomberie'],
      avgRating: 4.5,
      reviewCount: 2,
      photoUrl: null,
      reviews: [
        { rating: 5, comment: 'Travail propre et rapide.', author: 'Yasmine M.', createdAt: '2026-12-05T10:00:00Z' },
        { rating: 4, comment: 'Ponctuel.', author: 'Ali S.', createdAt: '2026-12-04T10:00:00Z' },
      ],
    });
    await fixture.whenStable();

    const content = text(fixture);
    // US14: average written in words and the list of reviews (short author name only)
    expect(content).toContain('4,5/5 · 2 avis');
    expect(content).toContain('Travail propre et rapide.');
    expect(content).toContain('Yasmine M.');
    expect(content).toContain('Ponctuel.');
    expect(content).toContain('Ahmed Trabelsi');
    expect(content).toContain('Électricité · Plomberie');
    expect(content).toContain('Ariana et ses alentours, dans un rayon de 15 km');
    expect(content).toContain('Installation électrique et dépannage.');
    expect(content).toContain('Envoyer une demande');
  });

  it('shows a fallback text when the provider has no description', async () => {
    const fixture = await render();
    http.expectOne('/api/providers/abc-123').flush({
      id: 'abc-123',
      name: 'Sami Ben Ali',
      bio: null,
      city: null,
      serviceRadiusKm: 10,
      services: [],
      avgRating: 0,
      reviewCount: 0,
      photoUrl: null,
      reviews: [],
    });
    await fixture.whenStable();

    expect(text(fixture)).toContain('pas encore ajouté de description');
    // US14 criterion 2: without reviews, « Aucun avis » is shown
    expect(text(fixture)).toContain('Aucun avis');
  });

  it('shows a clear error page when the profile does not exist', async () => {
    const fixture = await render('inconnu');
    http.expectOne('/api/providers/inconnu').flush({}, { status: 404, statusText: 'Not Found' });
    await fixture.whenStable();

    const content = text(fixture);
    expect(content).toContain('Ce profil n’existe pas');
    expect(content).not.toContain('Envoyer une demande');
  });
});
