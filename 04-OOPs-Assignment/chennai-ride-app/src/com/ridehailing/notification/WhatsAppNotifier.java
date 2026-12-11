package com.ridehailing.notification;

import com.ridehailing.model.user.User;
import com.ridehailing.time.SimulatedClock;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Bonus Open/Closed Principle demonstration: added without changing RideService.
 */
public class WhatsAppNotifier implements Notifier {
    private static final Set<RideEvent> WHATSAPP_EVENTS = EnumSet.of(
            RideEvent.CAPTAIN_ASSIGNED,
            RideEvent.RIDE_STARTED,
            RideEvent.RIDE_COMPLETED,
            RideEvent.PAYMENT_SUCCESS
    );

    private final NotificationLog log;
    private final SimulatedClock clock;

    public WhatsAppNotifier(NotificationLog log, SimulatedClock clock) {
        this.log = Objects.requireNonNull(log);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public boolean handles(RideEvent event) {
        return WHATSAPP_EVENTS.contains(event);
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        if (handles(event)) {
            log.record(clock.now(), recipient, "WHATSAPP", event, message);
        }
    }
}
