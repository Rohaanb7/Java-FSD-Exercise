package com.example.approvalflow.dto;

import jakarta.validation.constraints.NotNull;

public record UserActiveUpdateDto(
        @NotNull(message = "Active flag is required")
        Boolean active
) {
}
