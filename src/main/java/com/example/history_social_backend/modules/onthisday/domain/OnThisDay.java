
package com.example.history_social_backend.modules.onthisday.domain;

import java.time.LocalDate;
import java.util.UUID;

import com.example.history_social_backend.common.utils.UuidV7;
import com.example.history_social_backend.modules.post.domain.Post;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Entity
@Table(name = "on_this_day")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class OnThisDay {

    @Id
    @UuidV7
    @Column(updatable = false, nullable = false, columnDefinition = "uuid")
    UUID id;

    @Column(name = "event_date", nullable = false)
    LocalDate eventDate;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "discussion_post_id", nullable = false, unique = true)
    Post discussionPost;
}
