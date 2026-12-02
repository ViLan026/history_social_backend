package com.example.history_social_backend.modules.post.dto.request;

import com.example.history_social_backend.modules.post.domain.PostStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminUpdatePostStatusRequest {
    @NotNull(message = "Post status is required")
    private PostStatus status;

    @NotBlank(message = "Reason is required")
    @Size(max = 2000, message = "Reason must not exceed 2000 characters")
    private String reason;
}