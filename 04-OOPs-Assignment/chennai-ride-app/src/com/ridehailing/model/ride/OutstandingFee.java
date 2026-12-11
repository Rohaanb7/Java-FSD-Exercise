package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;

import java.time.LocalDateTime;
import java.util.Objects;

public final class OutstandingFee {
    private final String rideId;
    private final Money amount;
    private final Captain owedToCaptain;
    private final CancellationReason reason;
    private final LocalDateTime assessedAt;

    public OutstandingFee(String rideId, Money amount, Captain owedToCaptain,
                          CancellationReason reason, LocalDateTime assessedAt) {
        this.rideId = Objects.requireNonNull(rideId, "Ride ID cannot be null");
        this.amount = Objects.requireNonNull(amount, "Fee amount cannot be null");
        this.owedToCaptain = owedToCaptain;
        this.reason = Objects.requireNonNull(reason, "Reason cannot be null");
        this.assessedAt = Objects.requireNonNull(assessedAt, "Assessed time cannot be null");
    }

    public String getRideId() {
        return rideId;
    }

    public Money getAmount() {
        return amount;
    }

    public Captain getOwedToCaptain() {
        return owedToCaptain;
    }

    public CancellationReason getReason() {
        return reason;
    }

    public LocalDateTime getAssessedAt() {
        return assessedAt;
    }

    @Override
    public String toString() {
        String captainStr = owedToCaptain != null ? owedToCaptain.getName() + " (" + owedToCaptain.getId() + ")" : "Platform";
        return String.format("%s from %s for %s -> %s", amount, rideId, reason, captainStr);
    }
}
