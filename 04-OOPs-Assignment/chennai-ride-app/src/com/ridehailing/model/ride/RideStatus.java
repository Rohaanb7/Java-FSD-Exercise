package com.ridehailing.model.ride;

public enum RideStatus {
    REQUESTED("Requested", true, true),
    CAPTAIN_ASSIGNED("Captain Assigned", true, true),
    CAPTAIN_ARRIVED("Captain Arrived", true, true),
    IN_PROGRESS("In Progress", true, false),
    PAYMENT_PENDING("Payment Pending", false, false),
    COMPLETED("Completed", false, false),
    CANCELLED("Cancelled", false, false);

    private final String label;
    private final boolean active;
    private final boolean cancellable;

    RideStatus(String label, boolean active, boolean cancellable) {
        this.label = label;
        this.active = active;
        this.cancellable = cancellable;
    }

    public String getLabel() {
        return label;
    }

    public boolean isActive() {
        return active;
    }

    public boolean canBeCancelled() {
        return cancellable;
    }
}
