package com.training.employeemanagement.controller;

import com.training.employeemanagement.common.ApiResponse;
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
    public ResponseEntity<ApiResponse<EmployeeResponse>> create(@Valid @RequestBody EmployeeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Employee created successfully", service.createEmployee(request)));
    }

    @Operation(summary = "Get all employees")
    @GetMapping
    public ResponseEntity<ApiResponse<List<EmployeeResponse>>> getAll() {
        return ResponseEntity.ok(ApiResponse.success("Employees fetched successfully", service.getAllEmployees()));
    }

    @Operation(summary = "Get an employee by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<EmployeeResponse>> getById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success("Employee fetched successfully", service.getEmployeeById(id)));
    }

    @Operation(summary = "Update an employee")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<EmployeeResponse>> update(
            @PathVariable String id,
            @Valid @RequestBody EmployeeRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Employee updated successfully", service.updateEmployee(id, request)));
    }

    @Operation(summary = "Delete an employee")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        service.deleteEmployee(id);
        return ResponseEntity.ok(ApiResponse.success("Employee deleted successfully", null));
    }

    @Operation(summary = "Filter employees by department")
    @GetMapping("/department/{department}")
    public ResponseEntity<ApiResponse<List<EmployeeResponse>>> byDepartment(@PathVariable String department) {
        return ResponseEntity.ok(ApiResponse.success("Employees fetched successfully", service.getByDepartment(department)));
    }

    @Operation(summary = "Filter employees by employment type")
    @GetMapping("/type/{type}")
    public ResponseEntity<ApiResponse<List<EmployeeResponse>>> byType(@PathVariable String type) {
        return ResponseEntity.ok(ApiResponse.success("Employees fetched successfully", service.getByType(type)));
    }

    @Operation(summary = "Search employees by first name")
    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<EmployeeResponse>>> searchByFirstName(@RequestParam String firstName) {
        return ResponseEntity.ok(ApiResponse.success("Employees fetched successfully", service.searchByFirstName(firstName)));
    }

    @Operation(summary = "Get employees sorted by salary descending")
    @GetMapping("/sorted/salary")
    public ResponseEntity<ApiResponse<List<EmployeeResponse>>> sortedBySalary() {
        return ResponseEntity.ok(ApiResponse.success("Employees fetched successfully", service.getAllSortedBySalaryDesc()));
    }

    @Operation(summary = "Find employees with salary above a threshold")
    @GetMapping("/salary-above")
    public ResponseEntity<ApiResponse<List<EmployeeResponse>>> salaryAbove(@RequestParam Double amount) {
        return ResponseEntity.ok(ApiResponse.success("Employees fetched successfully", service.getBySalaryAbove(amount)));
    }

    @Operation(summary = "Calculate average salary by department")
    @GetMapping("/average-salary/department")
    public ResponseEntity<ApiResponse<Map<String, Double>>> averageSalaryByDepartment() {
        return ResponseEntity.ok(ApiResponse.success(
                "Average salary calculated successfully", service.getAverageSalaryByDepartment()));
    }

    @Operation(summary = "Get the highest-paid employee")
    @GetMapping("/highest-paid")
    public ResponseEntity<ApiResponse<EmployeeResponse>> highestPaid() {
        return ResponseEntity.ok(ApiResponse.success(
                "Highest-paid employee fetched successfully", service.getHighestPaidEmployee()));
    }

    @Operation(summary = "Find employees who joined between two dates")
    @GetMapping("/joined-between")
    public ResponseEntity<ApiResponse<List<EmployeeResponse>>> joinedBetween(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(ApiResponse.success(
                "Employees fetched successfully", service.getJoinedBetween(startDate, endDate)));
    }
}
