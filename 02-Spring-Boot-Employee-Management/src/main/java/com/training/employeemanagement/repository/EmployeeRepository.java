package com.training.employeemanagement.repository;

import com.training.employeemanagement.model.Employee;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends MongoRepository<Employee, String> {

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndEmployeeIdNot(String email, String employeeId);

    boolean existsByMobileNumber(String mobileNumber);

    boolean existsByMobileNumberAndEmployeeIdNot(String mobileNumber, String employeeId);

    List<Employee> findByDepartment(String department);

    List<Employee> findByEmploymentType(String employmentType);

    List<Employee> findByFirstNameContainingIgnoreCase(String firstName);

    List<Employee> findBySalaryGreaterThan(Double salary);

    List<Employee> findAllByOrderBySalaryDesc();

    Optional<Employee> findFirstByOrderBySalaryDesc();

    @Query("{ 'joiningDate': { '$gte': ?0, '$lte': ?1 } }")
    List<Employee> findJoinedBetweenInclusive(LocalDate startDate, LocalDate endDate);
}
