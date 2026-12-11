package com.example.approval.dto.request;

/** A person shown inside a request response (creator, reviewer, decider, history actor). */
public record RequestActorDto(
        String userId,
        String name,
        String role) {
}
