
package com.example.history_social_backend.modules.post.domain;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.example.history_social_backend.common.utils.UuidV7;
import com.fasterxml.jackson.databind.JsonNode;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Entity
@Table(name = "post_versions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PostVersion {

    @Id
    @UuidV7
    @Column(updatable = false, nullable = false, columnDefinition = "uuid")
    UUID id;

    @Column(name = "post_id", nullable = false)
    UUID postId;

    @Column(name = "version_number", nullable = false)
    Integer versionNumber;

    @Column(name = "editor_id")
    UUID editorId;

    @Column(nullable = false, length = 500)
    String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    String content;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "media_snapshot", nullable = false, columnDefinition = "jsonb")
    JsonNode mediaSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sources_snapshot", nullable = false, columnDefinition = "jsonb")
    JsonNode sourcesSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_snapshot", nullable = false, columnDefinition = "jsonb")
    JsonNode tagsSnapshot;

    @Column(name = "created_at", nullable = false, updatable = false)
    Instant createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
