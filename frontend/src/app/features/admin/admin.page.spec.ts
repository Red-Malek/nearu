import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AdminPage } from './admin.page';

describe('AdminPage', () => {
  let http: HttpTestingController;

  async function render() {
    TestBed.configureTestingModule({
      imports: [AdminPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminPage);
    fixture.detectChanges();
    http.expectOne('/api/admin/categories').flush([
      { id: 'c-1', slug: 'plomberie', name: 'Plomberie', active: true },
      { id: 'c-2', slug: 'chauffeurs', name: 'Chauffeurs', active: false },
    ]);
    http.expectOne('/api/admin/reviews').flush([
      {
        id: 'r-1', professionalName: 'Karim Jlassi', author: 'Yasmine M.', rating: 1,
        comment: 'Texte injurieux', hidden: false, statusLabel: 'Publié', createdAt: '2026-12-05T10:00:00Z',
      },
    ]);
    fixture.detectChanges();
    await fixture.whenStable();
    return fixture;
  }

  afterEach(() => http.verify());

  it('shows the category status in words, not only with a colour', async () => {
    const fixture = await render();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Plomberie');
    expect(text).toContain('Visible');
    expect(text).toContain('Masquée');
  });

  it('hides a review and reloads the list', async () => {
    const fixture = await render();
    const el = fixture.nativeElement as HTMLElement;
    (el.querySelector('[role="tab"]:nth-child(2)') as HTMLButtonElement).click();
    fixture.detectChanges();

    const hide = Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === 'Masquer');
    hide!.click();

    const req = http.expectOne('/api/admin/reviews/r-1/visibility');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ hidden: true });
    req.flush(null);
    http.expectOne('/api/admin/reviews').flush([]);
  });
});
