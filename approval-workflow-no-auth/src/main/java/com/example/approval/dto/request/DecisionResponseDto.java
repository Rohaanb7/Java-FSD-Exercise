package com.example.approval.dto.request;

import java.time.Instant;

public record DecisionResponseDto(
        String outcome,
        RequestActorDto by,
        String reason,
        Instant at) {
}
