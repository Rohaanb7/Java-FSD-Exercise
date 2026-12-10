package com.ridehailing.model.ride;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

public final class TimelineEntry {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final LocalDateTime time;
    private final RideStatus status;
    private final String note;

    public TimelineEntry(LocalDateTime time, RideStatus status, String note) {
        this.time = Objects.requireNonNull(time, "Timeline time cannot be null");
        this.status = Objects.requireNonNull(status, "Timeline status cannot be null");
        this.note = Objects.requireNonNull(note, "Timeline note cannot be null");
    }

    public LocalDateTime getTime() {
        return time;
    }

    public RideStatus getStatus() {
        return status;
    }

    public String getNote() {
        return note;
    }

    @Override
    public String toString() {
        return String.format("[%s] %-17s - %s", time.format(FMT), status.getLabel(), note);
    }
}
