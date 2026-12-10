package com.example.approvalflow.repository;

import com.example.approvalflow.enums.Role;
import com.example.approvalflow.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByEmail(String email);
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findByActiveTrue();
    List<User> findByActiveFalse();
    List<User> findByRole(Role role);
    List<User> findByRoleAndActiveTrue(Role role);
    List<User> findByNameContainingIgnoreCase(String name);
    long countByRole(Role role);
    List<User> findByActiveRequestCountGreaterThan(int count);
    List<User> findByEmailEndingWith(String domain);
    List<User> findByActiveTrueOrderByNameAsc();
}
