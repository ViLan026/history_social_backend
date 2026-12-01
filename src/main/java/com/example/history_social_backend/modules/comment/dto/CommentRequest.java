package com.example.history_social_backend.modules.comment.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CommentRequest {
    @NotNull(message = "Post ID không được để trống")
    UUID postId;

    UUID parentId;

    @NotBlank(message = "Comment không được để trống")
    @Size(max = 5000, message = "Comment không được vượt quá 5000 ký tự")
    String content;
}