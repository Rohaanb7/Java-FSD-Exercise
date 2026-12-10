package com.example.approvalflow.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.CreateUserDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.dto.UserActiveUpdateDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.repository.RequestRepository;
import com.example.approvalflow.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "spring.data.mongodb.uri=mongodb://localhost:27017/approval_flow_test_db")
class ApprovalFlowControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RequestRepository requestRepository;

    @BeforeEach
    void setUp() {
        requestRepository.deleteAll();
        userRepository.deleteAll();
    }

    @AfterEach
    void tearDown() {
        requestRepository.deleteAll();
        userRepository.deleteAll();
    }

    private String createUser(String name, String email, Role role) throws Exception {
        CreateUserDto dto = new CreateUserDto(name, email, "StrongPass123", role);
        MvcResult result = mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("data").get("id").asText();
    }

    @Test
    void endToEndApprovalWorkflowAndSoftDeleteWork() throws Exception {
        String creatorId = createUser("Asha Nair", "asha@approvalflow.test", Role.USER);
        String reviewerId = createUser("Ravi Kumar", "ravi@approvalflow.test", Role.REVIEWER);
        createUser("Priya Sharma", "priya@approvalflow.test", Role.ADMIN);

        assertTrue(userRepository.findByEmailIgnoreCase("asha@approvalflow.test")
                .orElseThrow().getPasswordHash().startsWith("$2"));

        CreateRequestDto createReq = new CreateRequestDto(
                "New laptop for data team",
                "High-memory workstation for analytics modeling.",
                RequestCategory.IT,
                RequestPriority.MEDIUM,
                creatorId
        );

        MvcResult createResult = mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Request created"))
                .andExpect(jsonPath("$.data.requestNo", startsWith("REQ-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.createdBy.userId").value(creatorId))
                .andExpect(jsonPath("$.data.history", hasSize(1)))
                .andReturn();

        String requestId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .get("data").get("id").asText();

        mockMvc.perform(get("/api/users/" + creatorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeRequestCount").value(1));

        SubmitRequestDto submitDto = new SubmitRequestDto(reviewerId, null, "Urgent onboarding need");
        mockMvc.perform(post("/api/requests/" + requestId + "/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submitDto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.assignedReviewer.userId").value(reviewerId))
                .andExpect(jsonPath("$.data.sla.dueAt", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data.history", hasSize(2)));

        mockMvc.perform(get("/api/requests/by-user/" + creatorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));

        mockMvc.perform(get("/api/requests/by-reviewer/" + reviewerId).param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));

        mockMvc.perform(post("/api/requests/" + requestId + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RequestDecisionDto(reviewerId, "Approved within budget"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.decision.outcome").value("APPROVED"))
                .andExpect(jsonPath("$.data.decision.by.userId").value(reviewerId))
                .andExpect(jsonPath("$.data.history", hasSize(3)));

        mockMvc.perform(get("/api/users/" + creatorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeRequestCount").value(0));

        mockMvc.perform(post("/api/requests/" + requestId + "/close")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RequestDecisionDto(reviewerId, "Fulfilled and closed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.closedAt", not(emptyOrNullString())));

        mockMvc.perform(delete("/api/requests/" + requestId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Request deleted"));

        mockMvc.perform(get("/api/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));

        mockMvc.perform(get("/api/requests/" + requestId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(404));

        ApprovalRequest storedDeleted = requestRepository.findById(requestId).orElseThrow();
        assertTrue(storedDeleted.isDeleted());
    }

    @Test
    void escalateRejectAndNegativeWorkflowRulesWork() throws Exception {
        String creatorId = createUser("Asha Nair", "asha@approvalflow.test", Role.USER);
        String reviewerId = createUser("Meena Iyer", "meena@approvalflow.test", Role.REVIEWER);
        String otherReviewerId = createUser("Ravi Kumar", "ravi@approvalflow.test", Role.REVIEWER);

        // Duplicate email rejected with 409
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateUserDto("Dup", "asha@approvalflow.test", "StrongPass123", Role.USER))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Unknown creator -> 404
        mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateRequestDto(
                                "Monitor", "Needs dual display", RequestCategory.IT, RequestPriority.LOW, "nonexistent"))))
                .andExpect(status().isNotFound());

        // Deactivate creator -> inactive creator cannot create request
        String inactiveId = createUser("Inactive User", "inactive@approvalflow.test", Role.USER);
        mockMvc.perform(patch("/api/users/" + inactiveId + "/active")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserActiveUpdateDto(false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateRequestDto(
                                "Monitor", "Needs dual display", RequestCategory.IT, RequestPriority.LOW, inactiveId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Creator is inactive"));

        // Create DRAFT -> cannot approve before submit
        MvcResult draftResult = mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateRequestDto(
                                "Procurement laptop", "Vendor quote attached",
                                RequestCategory.PROCUREMENT, RequestPriority.CRITICAL, creatorId))))
                .andExpect(status().isCreated())
                .andReturn();
        String reqId = objectMapper.readTree(draftResult.getResponse().getContentAsString())
                .get("data").get("id").asText();

        mockMvc.perform(post("/api/requests/" + reqId + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RequestDecisionDto(reviewerId, "Too early"))))
                .andExpect(status().isBadRequest());

        // Submit -> non-reviewer cannot approve; different reviewer cannot approve
        mockMvc.perform(post("/api/requests/" + reqId + "/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitRequestDto(reviewerId, null, null))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/requests/" + reqId + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RequestDecisionDto(creatorId, "Self approve"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/requests/" + reqId + "/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RequestDecisionDto(otherReviewerId, "Wrong reviewer"))))
                .andExpect(status().isBadRequest());

        // Escalate -> reject without reason fails -> reject with reason succeeds
        mockMvc.perform(post("/api/requests/" + reqId + "/escalate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RequestDecisionDto(reviewerId, "SLA at risk"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ESCALATED"))
                .andExpect(jsonPath("$.data.sla.breached").value(true));

        mockMvc.perform(post("/api/requests/" + reqId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RequestDecisionDto(reviewerId, "   "))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/requests/" + reqId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RequestDecisionDto(reviewerId, "Budget freeze"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.decision.outcome").value("REJECTED"));

        assertEquals(2, userRepository.countByRole(Role.REVIEWER));
    }

    @Test
    void validationErrorsAndOpenApiDocsAvailable() throws Exception {
        CreateRequestDto invalid = new CreateRequestDto(
                "",
                "Valid description",
                RequestCategory.FINANCE,
                RequestPriority.HIGH,
                ""
        );

        mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.createdByUserId").exists());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Approval Workflow API"));
    }
}
