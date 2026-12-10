package com.example.approvalflow.repository;

import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.model.ApprovalRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RequestRepository extends MongoRepository<ApprovalRequest, String> {
    Optional<ApprovalRequest> findByRequestNo(String requestNo);
    boolean existsByRequestNo(String requestNo);
    Optional<ApprovalRequest> findTopByRequestNoStartingWithOrderByRequestNoDesc(String prefix);

    List<ApprovalRequest> findByStatus(RequestStatus status);
    List<ApprovalRequest> findByPriority(RequestPriority priority);
    List<ApprovalRequest> findByCreatedByUserId(String userId);
    List<ApprovalRequest> findByCreatedByUserIdAndDeletedFalse(String userId);
    List<ApprovalRequest> findByAssignedReviewerUserId(String reviewerId);
    List<ApprovalRequest> findByAssignedReviewerUserIdAndStatusAndDeletedFalse(String reviewerId, RequestStatus status);
    List<ApprovalRequest> findByDeletedFalse();
    List<ApprovalRequest> findByStatusAndDeletedFalse(RequestStatus status);
    List<ApprovalRequest> findByPriorityIn(List<RequestPriority> priorities);
    Page<ApprovalRequest> findByDeletedFalse(Pageable pageable);
    Page<ApprovalRequest> findByStatusAndDeletedFalse(RequestStatus status, Pageable pageable);
    long countByStatus(RequestStatus status);
}
