package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateUserDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.DuplicateResourceException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public UserResponseDto createUser(CreateUserDto dto) {
        String email = dto.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        Instant now = Instant.now();
        User user = new User(
                dto.name().trim(),
                email,
                passwordEncoder.encode(dto.password()),
                dto.role(),
                true,
                0,
                now,
                now,
                0
        );
        return toResponse(userRepository.save(user));
    }

    public List<UserResponseDto> getAllUsers(Role role, Boolean active, String name) {
        List<User> users;
        if (name != null && !name.trim().isEmpty()) {
            users = userRepository.findByNameContainingIgnoreCase(name.trim());
        } else if (role != null && Boolean.TRUE.equals(active)) {
            users = userRepository.findByRoleAndActiveTrue(role);
        } else if (role != null) {
            users = userRepository.findByRole(role);
        } else if (Boolean.TRUE.equals(active)) {
            users = userRepository.findByActiveTrue();
        } else if (Boolean.FALSE.equals(active)) {
            users = userRepository.findByActiveFalse();
        } else {
            users = userRepository.findByActiveTrueOrderByNameAsc();
            List<User> inactive = userRepository.findByActiveFalse();
            users = new java.util.ArrayList<>(users);
            users.addAll(inactive);
        }
        return users.stream().map(this::toResponse).toList();
    }

    public UserResponseDto getUserById(String id) {
        return toResponse(findUserEntity(id));
    }

    public UserResponseDto updateActive(String id, boolean active) {
        User user = findUserEntity(id);
        user.setActive(active);
        user.setUpdatedAt(Instant.now());
        user.setVersion(user.getVersion() + 1);
        return toResponse(userRepository.save(user));
    }

    public User findUserEntity(String id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    public void adjustActiveRequestCount(String userId, int delta) {
        userRepository.findById(userId).ifPresent(user -> {
            int updated = Math.max(0, user.getActiveRequestCount() + delta);
            user.setActiveRequestCount(updated);
            user.setUpdatedAt(Instant.now());
            userRepository.save(user);
        });
    }

    public UserResponseDto toResponse(User user) {
        return new UserResponseDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getActiveRequestCount()
        );
    }
}
