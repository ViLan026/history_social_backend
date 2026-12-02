
package com.example.history_social_backend.modules.report.dto.request;

import com.example.history_social_backend.modules.report.domain.ReportStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReviewReportRequest {

    @NotNull(message = "Status is required")
    private ReportStatus status;

    @NotBlank(message = "Admin note is required")
    @Size(max = 1000, message = "Admin note must not exceed 1000 characters")
    private String adminNote;
}
