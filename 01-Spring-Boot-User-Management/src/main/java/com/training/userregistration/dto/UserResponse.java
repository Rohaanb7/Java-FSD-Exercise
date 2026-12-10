package com.training.userregistration.dto;

import com.training.userregistration.model.Status;

public record UserResponse(
        String id,
        String firstName,
        String lastName,
        String email,
        String mobileNumber,
        Status status
) {
}
