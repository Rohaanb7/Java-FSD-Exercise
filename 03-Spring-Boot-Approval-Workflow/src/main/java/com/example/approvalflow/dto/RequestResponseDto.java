package com.example.approvalflow.dto;

import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.model.ApprovalRequest;

import java.time.Instant;
import java.util.List;

public record RequestResponseDto(
        String id,
        String requestNo,
        String title,
        String description,
        RequestCategory category,
        RequestPriority priority,
        RequestStatus status,
        ApprovalRequest.UserSnapshot createdBy,
        ApprovalRequest.UserSnapshot assignedReviewer,
        Instant submittedAt,
        ApprovalRequest.SlaInfo sla,
        Instant escalatedAt,
        ApprovalRequest.Decision decision,
        Instant closedAt,
        boolean archived,
        Instant archivedAt,
        boolean deleted,
        Instant deletedAt,
        List<ApprovalRequest.HistoryEntry> history,
        Instant createdAt,
        Instant updatedAt,
        int version
) {
}
