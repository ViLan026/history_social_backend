
package com.example.history_social_backend.modules.onthisday.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.example.history_social_backend.modules.post.dto.request.PostSourceRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class OnThisDayRequest {

    @NotNull(message = "Ngày sự kiện không được để trống")
    LocalDate eventDate;

    @NotBlank(message = "Mô tả sự kiện không được để trống")
    String description;

    @NotBlank(message = "Tiêu đề không được để trống")
    @Size(max = 500, message = "Tiêu đề tối đa 500 ký tự")
    String title;

    Set<String> tagNames;

    @Valid
    List<PostSourceRequest> sources = new ArrayList<>();
}
