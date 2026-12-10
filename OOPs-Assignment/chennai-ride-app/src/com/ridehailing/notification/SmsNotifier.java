package com.ridehailing.notification;

import com.ridehailing.model.user.User;
import com.ridehailing.time.SimulatedClock;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

public class SmsNotifier implements Notifier {
    private static final Set<RideEvent> IMPORTANT_EVENTS = EnumSet.of(
            RideEvent.CAPTAIN_ASSIGNED,
            RideEvent.RIDE_COMPLETED,
            RideEvent.PAYMENT_SUCCESS,
            RideEvent.PAYMENT_FAILED,
            RideEvent.RIDE_CANCELLED
    );

    private final NotificationLog log;
    private final SimulatedClock clock;

    public SmsNotifier(NotificationLog log, SimulatedClock clock) {
        this.log = Objects.requireNonNull(log);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public boolean handles(RideEvent event) {
        return IMPORTANT_EVENTS.contains(event);
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        if (handles(event)) {
            log.record(clock.now(), recipient, "SMS", event, message);
        }
    }
}
