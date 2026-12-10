package com.example.approvalflow.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(
        title = "Approval Workflow API",
        version = "1.0",
        description = "Spring Boot Approval Workflow REST API backed by two MongoDB collections (users and requests)"
))
public class OpenApiConfig {
}
