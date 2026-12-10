package com.training.userregistration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = "spring.data.mongodb.uri=mongodb://localhost:27017/user_registration_test_db")
class UserRegistrationApplicationTests {

    @Test
    void contextLoads() {
    }
}
