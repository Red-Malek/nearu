package com.nearu.backend.photo;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * SQL for US20 (profile photo), on the V1 table stored_files: the photo of a user is their latest
 * PROFILE_PHOTO file that is not deleted. No new column, no migration.
 */
@Repository
public class PhotoRepository {

    static final String PURPOSE = "PROFILE_PHOTO";

    /** A public file ready to be sent to the browser. */
    public record PublicFile(String storageKey, String contentType) {
    }

    private final JdbcClient jdbc;

    public PhotoRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UUID> findCurrentPhotoId(UUID ownerId) {
        return jdbc.sql("""
                SELECT id FROM stored_files
                WHERE owner_id = :ownerId AND purpose = :purpose AND deleted_at IS NULL
                ORDER BY created_at DESC
                LIMIT 1
                """)
            .param("ownerId", ownerId)
            .param("purpose", PURPOSE)
            .query(UUID.class)
            .optional();
    }

    public UUID insert(UUID ownerId, String storageKey, String originalName, String contentType, long size,
            String sha256) {
        return jdbc.sql("""
                INSERT INTO stored_files (owner_id, purpose, storage_key, original_name, content_type, size_bytes,
                                          sha256, visibility)
                VALUES (:ownerId, :purpose, :key, :name, :type, :size, :sha256, 'PUBLIC')
                RETURNING id
                """)
            .param("ownerId", ownerId)
            .param("purpose", PURPOSE)
            .param("key", storageKey)
            .param("name", originalName)
            .param("type", contentType)
            .param("size", size)
            .param("sha256", sha256)
            .query(UUID.class)
            .single();
    }

    /** Soft delete, like the rest of NearU: the row stays, it is only marked deleted. */
    public void deletePhotos(UUID ownerId) {
        jdbc.sql("""
                UPDATE stored_files SET deleted_at = now(), updated_at = now()
                WHERE owner_id = :ownerId AND purpose = :purpose AND deleted_at IS NULL
                """)
            .param("ownerId", ownerId)
            .param("purpose", PURPOSE)
            .update();
    }

    public Optional<PublicFile> findPublicFile(UUID id) {
        return jdbc.sql("""
                SELECT storage_key, content_type FROM stored_files
                WHERE id = :id AND visibility = 'PUBLIC' AND deleted_at IS NULL
                """)
            .param("id", id)
            .query((rs, i) -> new PublicFile(rs.getString("storage_key"), rs.getString("content_type")))
            .optional();
    }
}
