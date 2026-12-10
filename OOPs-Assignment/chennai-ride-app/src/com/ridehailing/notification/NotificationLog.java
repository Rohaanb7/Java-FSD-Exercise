package com.ridehailing.notification;

import com.ridehailing.model.user.User;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class NotificationLog {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm");

    public record Entry(LocalDateTime time, String userId, String userName, String channel,
                        RideEvent event, String message) {
        @Override
        public String toString() {
            return String.format("[%s][%s -> %s (%s)][%s] %s",
                    time.format(FMT), channel, userName, userId, event, message);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public void record(LocalDateTime time, User recipient, String channel, RideEvent event, String message) {
        Objects.requireNonNull(recipient, "Recipient cannot be null");
        entries.add(new Entry(time, recipient.getId(), recipient.getName(), channel, event, message));
    }

    public List<Entry> getAll() {
        return Collections.unmodifiableList(entries);
    }

    public List<Entry> getForUser(User user) {
        Objects.requireNonNull(user, "User cannot be null");
        return entries.stream().filter(e -> e.userId().equals(user.getId())).toList();
    }

    public String printForUser(User user) {
        StringBuilder sb = new StringBuilder();
        sb.append("Notifications for ").append(user.getName()).append(" (").append(user.getId()).append("):\n");
        for (Entry entry : getForUser(user)) {
            sb.append("  ").append(entry).append('\n');
        }
        return sb.toString();
    }
}
