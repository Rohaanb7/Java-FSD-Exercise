package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import com.example.approvalflow.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class RequestService {

    private final RequestRepository requestRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final RequestNumberService requestNumberService;

    public RequestService(RequestRepository requestRepository,
                          UserRepository userRepository,
                          UserService userService,
                          RequestNumberService requestNumberService) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.requestNumberService = requestNumberService;
    }

    public RequestResponseDto create(CreateRequestDto dto) {
        User creator = userService.findUserEntity(dto.createdByUserId());
        if (!creator.isActive()) {
            throw new BadRequestException("Creator is inactive");
        }

        Instant now = Instant.now();
        ApprovalRequest request = new ApprovalRequest();
        request.setRequestNo(requestNumberService.nextRequestNumber());
        request.setTitle(dto.title().trim());
        request.setDescription(dto.description().trim());
        request.setCategory(dto.category());
        request.setPriority(dto.priority());
        request.setStatus(RequestStatus.DRAFT);
        request.setCreatedBy(new ApprovalRequest.UserSnapshot(creator.getId(), creator.getName()));
        request.setArchived(false);
        request.setDeleted(false);
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(0);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "CREATED", null, RequestStatus.DRAFT, toActor(creator), "Request created as DRAFT", now
        ));

        ApprovalRequest saved = requestRepository.save(request);
        userService.adjustActiveRequestCount(creator.getId(), 1);
        return toResponse(saved);
    }

    public List<RequestResponseDto> getAll(RequestStatus status, int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Invalid pagination parameters");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        var results = status == null
                ? requestRepository.findByDeletedFalse(pageable)
                : requestRepository.findByStatusAndDeletedFalse(status, pageable);
        return results.stream().map(this::toResponse).toList();
    }

    public RequestResponseDto getById(String id) {
        return toResponse(findActiveRequest(id));
    }

    public List<RequestResponseDto> getByCreator(String userId) {
        userService.findUserEntity(userId);
        return requestRepository.findByCreatedByUserIdAndDeletedFalse(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public List<RequestResponseDto> getByReviewer(String reviewerId, RequestStatus status) {
        userService.findUserEntity(reviewerId);
        List<ApprovalRequest> requests = status == null
                ? requestRepository.findByAssignedReviewerUserId(reviewerId)
                        .stream().filter(r -> !r.isDeleted()).toList()
                : requestRepository.findByAssignedReviewerUserIdAndStatusAndDeletedFalse(reviewerId, status);
        return requests.stream().map(this::toResponse).toList();
    }

    public RequestResponseDto submit(String id, SubmitRequestDto dto) {
        ApprovalRequest request = findActiveRequest(id);
        if (request.getStatus() != RequestStatus.DRAFT) {
            throw new BadRequestException("Only DRAFT requests can be submitted");
        }

        User reviewer = resolveReviewer(dto != null ? dto.reviewerUserId() : null);
        Instant now = Instant.now();
        Instant dueAt = (dto != null && dto.dueAt() != null)
                ? dto.dueAt()
                : defaultDueAt(now, request.getPriority());

        boolean breached = now.isAfter(dueAt);
        request.setAssignedReviewer(new ApprovalRequest.UserSnapshot(reviewer.getId(), reviewer.getName()));
        request.setSubmittedAt(now);
        request.setSla(new ApprovalRequest.SlaInfo(dueAt, breached, breached ? now : null));
        request.setStatus(RequestStatus.PENDING);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);

        ApprovalRequest.DecisionActor actor = new ApprovalRequest.DecisionActor(
                request.getCreatedBy().getUserId(),
                request.getCreatedBy().getName(),
                Role.USER.name()
        );
        String remarks = (dto != null && dto.remarks() != null && !dto.remarks().isBlank())
                ? dto.remarks().trim()
                : "Submitted for review";
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "SUBMITTED", RequestStatus.DRAFT, RequestStatus.PENDING, actor, remarks, now
        ));

        return toResponse(requestRepository.save(request));
    }

    public RequestResponseDto approve(String id, RequestDecisionDto dto) {
        return decide(id, dto, RequestStatus.APPROVED, "APPROVED", "Request approved");
    }

    public RequestResponseDto reject(String id, RequestDecisionDto dto) {
        if (dto.reason() == null || dto.reason().trim().isEmpty()) {
            throw new BadRequestException("Rejection reason is required");
        }
        return decide(id, dto, RequestStatus.REJECTED, "REJECTED", dto.reason().trim());
    }

    public RequestResponseDto escalate(String id, RequestDecisionDto dto) {
        ApprovalRequest request = findActiveRequest(id);
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("Only PENDING requests can be escalated");
        }

        User actorUser = requireActiveReviewerOrAdmin(dto.reviewerUserId());
        Instant now = Instant.now();
        if (request.getSla() == null) {
            request.setSla(new ApprovalRequest.SlaInfo(now, true, now));
        } else {
            request.getSla().setBreached(true);
            if (request.getSla().getBreachedAt() == null) {
                request.getSla().setBreachedAt(now);
            }
        }

        request.setStatus(RequestStatus.ESCALATED);
        request.setEscalatedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);

        String remarks = (dto.reason() != null && !dto.reason().isBlank())
                ? dto.reason().trim()
                : "SLA breached and escalated";
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "ESCALATED", RequestStatus.PENDING, RequestStatus.ESCALATED, toActor(actorUser), remarks, now
        ));

        return toResponse(requestRepository.save(request));
    }

    public RequestResponseDto close(String id, RequestDecisionDto dto) {
        ApprovalRequest request = findActiveRequest(id);
        RequestStatus previous = request.getStatus();
        if (previous != RequestStatus.APPROVED && previous != RequestStatus.REJECTED && previous != RequestStatus.ESCALATED) {
            throw new BadRequestException("Only APPROVED, REJECTED, or ESCALATED requests can be closed");
        }

        User actorUser = userService.findUserEntity(dto.reviewerUserId());
        if (!actorUser.isActive()) {
            throw new BadRequestException("User account is inactive");
        }

        Instant now = Instant.now();
        request.setStatus(RequestStatus.CLOSED);
        request.setClosedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);

        String remarks = (dto.reason() != null && !dto.reason().isBlank())
                ? dto.reason().trim()
                : "Request closed";
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "CLOSED", previous, RequestStatus.CLOSED, toActor(actorUser), remarks, now
        ));

        ApprovalRequest saved = requestRepository.save(request);
        if (previous == RequestStatus.ESCALATED && request.getCreatedBy() != null) {
            userService.adjustActiveRequestCount(request.getCreatedBy().getUserId(), -1);
        }
        return toResponse(saved);
    }

    public RequestResponseDto archive(String id) {
        ApprovalRequest request = findActiveRequest(id);
        Instant now = Instant.now();
        request.setArchived(true);
        request.setArchivedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "ARCHIVED", request.getStatus(), request.getStatus(), null, "Request archived", now
        ));
        return toResponse(requestRepository.save(request));
    }

    public void softDelete(String id) {
        ApprovalRequest request = findActiveRequest(id);
        RequestStatus previous = request.getStatus();
        Instant now = Instant.now();
        request.setDeleted(true);
        request.setDeletedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "DELETED", previous, previous, null, "Request soft-deleted", now
        ));
        requestRepository.save(request);

        if ((previous == RequestStatus.DRAFT || previous == RequestStatus.PENDING || previous == RequestStatus.ESCALATED)
                && request.getCreatedBy() != null) {
            userService.adjustActiveRequestCount(request.getCreatedBy().getUserId(), -1);
        }
    }

    private RequestResponseDto decide(String id, RequestDecisionDto dto,
                                      RequestStatus targetStatus, String outcome, String defaultRemarks) {
        ApprovalRequest request = findActiveRequest(id);
        RequestStatus currentStatus = request.getStatus();
        if (currentStatus != RequestStatus.PENDING && currentStatus != RequestStatus.ESCALATED) {
            throw new BadRequestException("Only PENDING or ESCALATED requests can be decided");
        }

        User reviewer = requireActiveReviewerOrAdmin(dto.reviewerUserId());
        if (request.getAssignedReviewer() != null
                && reviewer.getRole() == Role.REVIEWER
                && !reviewer.getId().equals(request.getAssignedReviewer().getUserId())) {
            throw new BadRequestException("Only the assigned reviewer or an ADMIN can decide this request");
        }

        Instant now = Instant.now();
        if (request.getSla() != null
                && request.getSla().getDueAt() != null
                && now.isAfter(request.getSla().getDueAt())
                && !request.getSla().isBreached()) {
            request.getSla().setBreached(true);
            request.getSla().setBreachedAt(now);
        }

        String remarks = (dto.reason() != null && !dto.reason().isBlank())
                ? dto.reason().trim()
                : defaultRemarks;
        ApprovalRequest.DecisionActor actor = toActor(reviewer);

        request.setDecision(new ApprovalRequest.Decision(outcome, actor, remarks, now));
        request.setStatus(targetStatus);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                outcome, currentStatus, targetStatus, actor, remarks, now
        ));

        ApprovalRequest saved = requestRepository.save(request);
        if (request.getCreatedBy() != null) {
            userService.adjustActiveRequestCount(request.getCreatedBy().getUserId(), -1);
        }
        return toResponse(saved);
    }

    private ApprovalRequest findActiveRequest(String id) {
        ApprovalRequest request = requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found with id: " + id));
        if (request.isDeleted()) {
            throw new ResourceNotFoundException("Request not found with id: " + id);
        }
        return request;
    }

    private User resolveReviewer(String reviewerUserId) {
        if (reviewerUserId != null && !reviewerUserId.isBlank()) {
            return requireActiveReviewerOrAdmin(reviewerUserId);
        }
        return userRepository.findByRoleAndActiveTrue(Role.REVIEWER).stream()
                .findFirst()
                .or(() -> userRepository.findByRoleAndActiveTrue(Role.ADMIN).stream().findFirst())
                .orElseThrow(() -> new BadRequestException("No active reviewer available to assign"));
    }

    private User requireActiveReviewerOrAdmin(String userId) {
        User user = userService.findUserEntity(userId);
        if (!user.isActive()) {
            throw new BadRequestException("Reviewer account is inactive");
        }
        if (user.getRole() != Role.REVIEWER && user.getRole() != Role.ADMIN) {
            throw new BadRequestException("Only users with REVIEWER or ADMIN role can perform this action");
        }
        return user;
    }

    private Instant defaultDueAt(Instant from, RequestPriority priority) {
        long hours = switch (priority) {
            case CRITICAL -> 4;
            case HIGH -> 24;
            case MEDIUM -> 72;
            case LOW -> 120;
        };
        return from.plus(hours, ChronoUnit.HOURS);
    }

    private ApprovalRequest.DecisionActor toActor(User user) {
        return new ApprovalRequest.DecisionActor(user.getId(), user.getName(), user.getRole().name());
    }

    private RequestResponseDto toResponse(ApprovalRequest r) {
        return new RequestResponseDto(
                r.getId(),
                r.getRequestNo(),
                r.getTitle(),
                r.getDescription(),
                r.getCategory(),
                r.getPriority(),
                r.getStatus(),
                r.getCreatedBy(),
                r.getAssignedReviewer(),
                r.getSubmittedAt(),
                r.getSla(),
                r.getEscalatedAt(),
                r.getDecision(),
                r.getClosedAt(),
                r.isArchived(),
                r.getArchivedAt(),
                r.isDeleted(),
                r.getDeletedAt(),
                r.getHistory(),
                r.getCreatedAt(),
                r.getUpdatedAt(),
                r.getVersion()
        );
    }
}
