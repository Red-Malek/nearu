package com.nearu.backend.photo;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.photo.PhotoRepository.PublicFile;

/**
 * US20: a user adds (or removes) a profile photo. Rule: a valid photo (type and size) only.
 * The type is checked from the first bytes of the file, not from its name or the browser's word.
 */
@Service
public class PhotoService {

    static final int MAX_BYTES = 2 * 1024 * 1024;

    static final String TOO_BIG = "La photo ne doit pas dépasser 2 Mo.";

    static final String BAD_TYPE = "Format non accepté : choisissez une image JPEG, PNG ou WebP.";

    /** The photo, ready to be sent to the browser. */
    public record PhotoFile(byte[] bytes, String contentType) {
    }

    public record PhotoResponse(String photoUrl) {
    }

    private final PhotoRepository repository;

    private final PhotoStorage storage;

    public PhotoService(PhotoRepository repository, PhotoStorage storage) {
        this.repository = repository;
        this.storage = storage;
    }

    @Transactional
    public PhotoResponse upload(UUID userId, String originalName, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw ApiException.badRequest("Choisissez une photo.");
        }
        if (bytes.length > MAX_BYTES) {
            throw ApiException.badRequest(TOO_BIG);
        }
        ImageType type = ImageType.detect(bytes).orElseThrow(() -> ApiException.badRequest(BAD_TYPE));

        String key = UUID.randomUUID() + "." + type.extension;
        storage.save(key, bytes);
        repository.deletePhotos(userId);
        String name = originalName == null || originalName.isBlank() ? "photo." + type.extension : originalName;
        UUID id = repository.insert(userId, key, name.length() > 200 ? name.substring(0, 200) : name,
                type.contentType, bytes.length, sha256(bytes));
        return new PhotoResponse(urlOf(id));
    }

    @Transactional
    public void remove(UUID userId) {
        repository.deletePhotos(userId);
    }

    @Transactional(readOnly = true)
    public Optional<String> photoUrl(UUID userId) {
        return repository.findCurrentPhotoId(userId).map(PhotoService::urlOf);
    }

    @Transactional(readOnly = true)
    public PhotoFile load(UUID fileId) {
        PublicFile file = repository.findPublicFile(fileId)
            .orElseThrow(() -> ApiException.notFound("Photo introuvable."));
        try {
            return new PhotoFile(storage.read(file.storageKey()), file.contentType());
        }
        catch (IOException ex) {
            throw ApiException.notFound("Photo introuvable.");
        }
    }

    public static String urlOf(UUID fileId) {
        return "/api/files/" + fileId;
    }

    /** The three accepted formats, recognised by their signature (first bytes). */
    enum ImageType {
        JPEG("image/jpeg", "jpg"), PNG("image/png", "png"), WEBP("image/webp", "webp");

        final String contentType;

        final String extension;

        ImageType(String contentType, String extension) {
            this.contentType = contentType;
            this.extension = extension;
        }

        static Optional<ImageType> detect(byte[] b) {
            if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
                return Optional.of(JPEG);
            }
            if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
                return Optional.of(PNG);
            }
            if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W'
                    && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
                return Optional.of(WEBP);
            }
            return Optional.empty();
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        }
        catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
