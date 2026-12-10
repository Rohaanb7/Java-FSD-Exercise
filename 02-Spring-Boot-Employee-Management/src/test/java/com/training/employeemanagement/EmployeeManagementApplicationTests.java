package com.training.employeemanagement;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = "spring.data.mongodb.uri=mongodb://localhost:27017/employee_management_test_db")
class EmployeeManagementApplicationTests {

    @Test
    void contextLoads() {
    }
}
