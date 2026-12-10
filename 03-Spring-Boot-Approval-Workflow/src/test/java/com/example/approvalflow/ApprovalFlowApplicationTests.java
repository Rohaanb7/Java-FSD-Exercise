package com.example.approvalflow;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = "spring.data.mongodb.uri=mongodb://localhost:27017/approval_flow_test_db")
class ApprovalFlowApplicationTests {

    @Test
    void contextLoads() {
    }
}
