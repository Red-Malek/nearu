package com.nearu.backend.photo;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.photo.PhotoService.PhotoFile;
import com.nearu.backend.photo.PhotoService.PhotoResponse;

/**
 * US20 endpoints.
 * <ul>
 * <li>POST / DELETE /api/me/photo: the connected user's own photo (any role, see SecurityConfig);</li>
 * <li>GET /api/files/{id}: public photo, shown on the public profile without an account.</li>
 * </ul>
 */
@RestController
public class PhotoController {

    private final PhotoService service;

    public PhotoController(PhotoService service) {
        this.service = service;
    }

    @PostMapping(path = "/api/me/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PhotoResponse upload(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file) {
        try {
            return service.upload(UUID.fromString(jwt.getSubject()), file.getOriginalFilename(), file.getBytes());
        }
        catch (IOException ex) {
            throw ApiException.badRequest("La photo n'a pas pu être lue. Réessayez.");
        }
    }

    @DeleteMapping("/api/me/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt) {
        service.remove(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/api/files/{id}")
    public ResponseEntity<byte[]> file(@PathVariable UUID id) {
        PhotoFile photo = service.load(id);
        // A new photo gets a new id: the old URL can be cached safely
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(photo.contentType()))
            .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
            .body(photo.bytes());
    }
}
