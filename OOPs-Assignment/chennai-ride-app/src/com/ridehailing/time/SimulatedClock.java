package com.ridehailing.time;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

public class SimulatedClock {
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private LocalDateTime currentTime;

    public SimulatedClock(LocalDateTime initialTime) {
        this.currentTime = Objects.requireNonNull(initialTime, "Initial time cannot be null");
    }

    public LocalDateTime now() {
        return currentTime;
    }

    public LocalDateTime advanceMinutes(long minutes) {
        if (minutes < 0) {
            throw new IllegalArgumentException("Simulated clock cannot move backwards");
        }
        currentTime = currentTime.plusMinutes(minutes);
        return currentTime;
    }

    public LocalDateTime advanceTo(LocalDateTime targetTime) {
        Objects.requireNonNull(targetTime, "Target time cannot be null");
        if (targetTime.isBefore(currentTime)) {
            throw new IllegalArgumentException("Target time cannot be earlier than current simulated time");
        }
        currentTime = targetTime;
        return currentTime;
    }

    public String formattedTime() {
        return currentTime.format(FORMATTER);
    }
}
