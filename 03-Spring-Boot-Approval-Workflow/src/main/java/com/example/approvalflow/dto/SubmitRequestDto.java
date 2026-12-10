package com.example.approvalflow.dto;

import java.time.Instant;

public record SubmitRequestDto(
        String reviewerUserId,
        Instant dueAt,
        String remarks
) {
}
