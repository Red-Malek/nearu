package com.nearu.backend.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.nearu.backend.common.error.ApiException;

@ExtendWith(MockitoExtension.class)
class PhotoServiceTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID FILE = UUID.randomUUID();

    private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0 };
    private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0 };

    @Mock
    private PhotoRepository repository;

    @Mock
    private PhotoStorage storage;

    @InjectMocks
    private PhotoService service;

    @Test
    void validPngReplacesThePreviousPhoto() {
        when(repository.insert(eq(USER), anyString(), eq("moi.png"), eq("image/png"), eq((long) PNG.length),
                anyString())).thenReturn(FILE);

        var response = service.upload(USER, "moi.png", PNG);

        assertThat(response.photoUrl()).isEqualTo("/api/files/" + FILE);
        verify(storage).save(org.mockito.ArgumentMatchers.endsWith(".png"), eq(PNG));
        verify(repository).deletePhotos(USER);
    }

    @Test
    void typeComesFromTheFileContentNotFromItsName() {
        when(repository.insert(eq(USER), anyString(), eq("photo.gif"), eq("image/jpeg"), anyLong(), anyString()))
            .thenReturn(FILE);

        service.upload(USER, "photo.gif", JPEG);

        verify(storage).save(org.mockito.ArgumentMatchers.endsWith(".jpg"), eq(JPEG));
    }

    @Test
    void fileThatIsNotAnImageIsRefused() {
        byte[] pdf = "%PDF-1.7 fake".getBytes();

        assertError(() -> service.upload(USER, "photo.png", pdf), HttpStatus.BAD_REQUEST, PhotoService.BAD_TYPE);
        verifyNothingSaved();
    }

    @Test
    void photoOver2MbIsRefused() {
        byte[] big = Arrays.copyOf(PNG, PhotoService.MAX_BYTES + 1);

        assertError(() -> service.upload(USER, "grande.png", big), HttpStatus.BAD_REQUEST, PhotoService.TOO_BIG);
        verifyNothingSaved();
    }

    @Test
    void emptyFileIsRefused() {
        assertError(() -> service.upload(USER, "vide.png", new byte[0]), HttpStatus.BAD_REQUEST, null);
        verifyNothingSaved();
    }

    @Test
    void deletedOrUnknownPhotoGivesNotFound() {
        when(repository.findPublicFile(FILE)).thenReturn(Optional.empty());

        assertError(() -> service.load(FILE), HttpStatus.NOT_FOUND, null);
    }

    private void verifyNothingSaved() {
        verify(storage, never()).save(anyString(), any());
        verify(repository, never()).insert(any(), anyString(), anyString(), anyString(), anyLong(), anyString());
        verify(repository, never()).deletePhotos(any());
    }

    private static void assertError(Runnable call, HttpStatus expected, String message) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, ex -> {
            assertThat(ex.getStatus()).isEqualTo(expected);
            if (message != null) {
                assertThat(ex.getMessage()).isEqualTo(message);
            }
        });
    }
}
