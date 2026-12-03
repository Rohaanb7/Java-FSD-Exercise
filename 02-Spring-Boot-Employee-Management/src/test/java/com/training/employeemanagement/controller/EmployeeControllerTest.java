package com.training.employeemanagement.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.training.employeemanagement.dto.EmployeeRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class EmployeeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private EmployeeRequest buildRequest(String firstName, String email, String mobile,
                                         String department, Double salary, LocalDate joiningDate) {
        EmployeeRequest r = new EmployeeRequest();
        r.setFirstName(firstName);
        r.setLastName("Kumar");
        r.setEmail(email);
        r.setMobileNumber(mobile);
        r.setDateOfBirth(LocalDate.now().minusYears(28));
        r.setGender("MALE");
        r.setDepartment(department);
        r.setDesignation("Software Developer");
        r.setSalary(salary);
        r.setJoiningDate(joiningDate);
        r.setEmploymentType("FULL_TIME");
        r.setExperience(3);
        r.setSkills(List.of("Java", "Spring Boot", "MongoDB"));
        r.setPinCode("600119");
        r.setAddress("Sholinganallur, Chennai, Tamil Nadu");
        return r;
    }

    @Test
    void crudAndFilterFlowSucceeds() throws Exception {
        LocalDate join = LocalDate.now().plusDays(10);
        EmployeeRequest arun = buildRequest("Arun", "Arun@gmail.com", "9876543210", "IT", 45000.0, join);

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(arun)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value(1))
                .andExpect(jsonPath("$.email").value("arun@gmail.com"))
                .andExpect(jsonPath("$.department").value("IT"));

        mockMvc.perform(get("/api/employees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/employees/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Arun"));

        mockMvc.perform(get("/api/employees/department/it"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/employees/type/full_time"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        arun.setSalary(52000.0);
        arun.setDepartment("HR");
        mockMvc.perform(put("/api/employees/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(arun)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salary").value(52000.0))
                .andExpect(jsonPath("$.department").value("HR"));

        mockMvc.perform(delete("/api/employees/1"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/employees/1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void practiceChallengesEndpointsWork() throws Exception {
        LocalDate join1 = LocalDate.now().plusDays(5);
        LocalDate join2 = LocalDate.now().plusDays(20);
        EmployeeRequest e1 = buildRequest("Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, join1);
        EmployeeRequest e2 = buildRequest("Priya", "priya@gmail.com", "9876543211", "IT", 75000.0, join2);
        EmployeeRequest e3 = buildRequest("Karthik", "karthik@gmail.com", "9876543212", "FINANCE", 60000.0, join1);

        for (EmployeeRequest e : List.of(e1, e2, e3)) {
            mockMvc.perform(post("/api/employees")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(e)))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/employees/search").param("firstName", "aru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].firstName").value("Arun"));

        mockMvc.perform(get("/api/employees/sorted/salary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].salary").value(75000.0))
                .andExpect(jsonPath("$[2].salary").value(45000.0));

        mockMvc.perform(get("/api/employees/salary-above").param("amount", "50000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/employees/average-salary/department"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.IT").value(60000.0))
                .andExpect(jsonPath("$.FINANCE").value(60000.0));

        mockMvc.perform(get("/api/employees/highest-paid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Priya"));

        mockMvc.perform(get("/api/employees/joined-between")
                        .param("startDate", join1.toString())
                        .param("endDate", join1.plusDays(3).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void duplicateAndBusinessRulesReturnExpectedErrors() throws Exception {
        LocalDate join = LocalDate.now().plusDays(10);
        EmployeeRequest base = buildRequest("Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, join);

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(base)))
                .andExpect(status().isCreated());

        EmployeeRequest dupEmail = buildRequest("Arun2", "arun@gmail.com", "9876543299", "IT", 45000.0, join);
        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupEmail)))
                .andExpect(status().isConflict());

        EmployeeRequest dupMobile = buildRequest("Arun3", "arun3@gmail.com", "9876543210", "IT", 45000.0, join);
        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupMobile)))
                .andExpect(status().isConflict());

        EmployeeRequest underage = buildRequest("Young", "young@gmail.com", "9876543222", "IT", 45000.0, join);
        underage.setDateOfBirth(LocalDate.now().minusYears(16));
        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(underage)))
                .andExpect(status().isBadRequest());

        EmployeeRequest dupSkills = buildRequest("Skill", "skill@gmail.com", "9876543233", "IT", 45000.0, join);
        dupSkills.setSkills(List.of("Java", "java"));
        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupSkills)))
                .andExpect(status().isBadRequest());

        EmployeeRequest implausibleExp = buildRequest("Exp", "exp@gmail.com", "9876543244", "IT", 45000.0, join);
        implausibleExp.setDateOfBirth(LocalDate.now().minusYears(20));
        implausibleExp.setExperience(10);
        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(implausibleExp)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void fieldValidationsAndOpenApiDocs() throws Exception {
        EmployeeRequest bad = buildRequest("A", "bad-email", "123", "IT", 5000.0, LocalDate.now().minusDays(1));
        bad.setPinCode("12");
        bad.setExperience(50);

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bad)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messages.firstName").exists())
                .andExpect(jsonPath("$.messages.email").exists())
                .andExpect(jsonPath("$.messages.mobileNumber").exists())
                .andExpect(jsonPath("$.messages.salary").exists())
                .andExpect(jsonPath("$.messages.joiningDate").exists())
                .andExpect(jsonPath("$.messages.pinCode").exists())
                .andExpect(jsonPath("$.messages.experience").exists());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Employee Management API"));
    }
}
