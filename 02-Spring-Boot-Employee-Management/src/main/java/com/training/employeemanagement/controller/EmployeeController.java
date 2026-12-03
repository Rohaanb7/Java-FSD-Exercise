package com.training.employeemanagement.controller;

import com.training.employeemanagement.dto.EmployeeRequest;
import com.training.employeemanagement.dto.EmployeeResponse;
import com.training.employeemanagement.service.EmployeeService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {
    private final EmployeeService service;

    public EmployeeController(EmployeeService service) {
        this.service = service;
    }

    @Operation(summary = "Create a new employee")
    @PostMapping
    public ResponseEntity<EmployeeResponse> create(@Valid @RequestBody EmployeeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createEmployee(request));
    }

    @Operation(summary = "Get all employees")
    @GetMapping
    public ResponseEntity<List<EmployeeResponse>> getAll() {
        return ResponseEntity.ok(service.getAllEmployees());
    }

    @Operation(summary = "Get an employee by ID")
    @GetMapping("/{id}")
    public ResponseEntity<EmployeeResponse> getById(@PathVariable Integer id) {
        return ResponseEntity.ok(service.getEmployeeById(id));
    }

    @Operation(summary = "Update an employee")
    @PutMapping("/{id}")
    public ResponseEntity<EmployeeResponse> update(@PathVariable Integer id, @Valid @RequestBody EmployeeRequest request) {
        return ResponseEntity.ok(service.updateEmployee(id, request));
    }

    @Operation(summary = "Delete an employee")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Integer id) {
        service.deleteEmployee(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Filter employees by department")
    @GetMapping("/department/{department}")
    public ResponseEntity<List<EmployeeResponse>> byDepartment(@PathVariable String department) {
        return ResponseEntity.ok(service.getByDepartment(department));
    }

    @Operation(summary = "Filter employees by employment type")
    @GetMapping("/type/{type}")
    public ResponseEntity<List<EmployeeResponse>> byType(@PathVariable String type) {
        return ResponseEntity.ok(service.getByType(type));
    }

    @Operation(summary = "Search employees by first name")
    @GetMapping("/search")
    public ResponseEntity<List<EmployeeResponse>> searchByFirstName(@RequestParam String firstName) {
        return ResponseEntity.ok(service.searchByFirstName(firstName));
    }

    @Operation(summary = "Get employees sorted by salary descending")
    @GetMapping("/sorted/salary")
    public ResponseEntity<List<EmployeeResponse>> sortedBySalary() {
        return ResponseEntity.ok(service.getAllSortedBySalaryDesc());
    }

    @Operation(summary = "Find employees with salary above a threshold")
    @GetMapping("/salary-above")
    public ResponseEntity<List<EmployeeResponse>> salaryAbove(@RequestParam Double amount) {
        return ResponseEntity.ok(service.getBySalaryAbove(amount));
    }

    @Operation(summary = "Calculate average salary by department")
    @GetMapping("/average-salary/department")
    public ResponseEntity<Map<String, Double>> averageSalaryByDepartment() {
        return ResponseEntity.ok(service.getAverageSalaryByDepartment());
    }

    @Operation(summary = "Get the highest-paid employee")
    @GetMapping("/highest-paid")
    public ResponseEntity<EmployeeResponse> highestPaid() {
        return ResponseEntity.ok(service.getHighestPaidEmployee());
    }

    @Operation(summary = "Find employees who joined between two dates")
    @GetMapping("/joined-between")
    public ResponseEntity<List<EmployeeResponse>> joinedBetween(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(service.getJoinedBetween(startDate, endDate));
    }
}
