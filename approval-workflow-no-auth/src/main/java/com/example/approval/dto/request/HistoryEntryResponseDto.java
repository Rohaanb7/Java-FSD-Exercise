package com.example.approval.dto.request;

import com.example.approval.model.enums.RequestStatus;
import java.time.Instant;

public record HistoryEntryResponseDto(
        String action,
        RequestStatus fromStatus,
        RequestStatus toStatus,
        RequestActorDto performedBy,
        String remarks,
        Instant at) {
}
