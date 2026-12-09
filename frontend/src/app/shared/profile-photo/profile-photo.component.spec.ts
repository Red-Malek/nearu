import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthService } from '../../core/auth/auth.service';
import { checkPhoto } from '../../core/photo.service';
import { ProfilePhotoComponent } from './profile-photo.component';

describe('checkPhoto', () => {
  it('accepts JPEG, PNG and WebP up to 2 MB', () => {
    expect(checkPhoto(new File(['x'], 'moi.jpg', { type: 'image/jpeg' }))).toBeNull();
    expect(checkPhoto(new File(['x'], 'moi.webp', { type: 'image/webp' }))).toBeNull();
  });

  it('refuses another type or a file over 2 MB, with a clear message', () => {
    expect(checkPhoto(new File(['x'], 'cv.pdf', { type: 'application/pdf' }))).toContain('Format non accepté');
    const big = new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'grande.png', { type: 'image/png' });
    expect(checkPhoto(big)).toBe('La photo ne doit pas dépasser 2 Mo.');
  });
});

describe('ProfilePhotoComponent', () => {
  it('uploads a valid photo and shows it everywhere through AuthService', () => {
    const setPhotoUrl = vi.fn();
    TestBed.configureTestingModule({
      imports: [ProfilePhotoComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { currentUser: () => null, setPhotoUrl } },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ProfilePhotoComponent);
    fixture.detectChanges();

    const input = { files: [new File(['x'], 'moi.png', { type: 'image/png' })], value: 'moi.png' };
    fixture.componentInstance.onFile({ target: input } as unknown as Event);

    const req = http.expectOne('/api/me/photo');
    expect(req.request.method).toBe('POST');
    expect(req.request.body instanceof FormData).toBe(true);
    req.flush({ photoUrl: '/api/files/f-1' });
    expect(setPhotoUrl).toHaveBeenCalledWith('/api/files/f-1');
    http.verify();
  });
});
