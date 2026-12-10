package com.example.approvalflow.dto;

import jakarta.validation.constraints.NotBlank;

public record RequestDecisionDto(
        @NotBlank(message = "Reviewer userId is required")
        String reviewerUserId,
        String reason
) {
}
