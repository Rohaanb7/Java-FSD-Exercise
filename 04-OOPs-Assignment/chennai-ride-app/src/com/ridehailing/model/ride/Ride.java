package com.ridehailing.model.ride;

import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.user.User;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

public final class Ride {
    private static int nextRideSeq = 5001;

    private final String id;
    private final RideRequest request;
    private final String otp;
    private final BigDecimal surgeMultiplier;
    private final FareEstimate fareEstimate;

    private RideStatus status;
    private Captain captain;
    private final Set<String> excludedCaptainIds = new HashSet<>();
    private final List<String> offerLog = new ArrayList<>();
    private final List<TimelineEntry> timeline = new ArrayList<>();

    private LocalDateTime assignedAt;
    private LocalDateTime expectedArrivalAt;
    private LocalDateTime arrivedAt;
    private LocalDateTime startedAt;
    private LocalDateTime expectedDropAt;
    private LocalDateTime completedAt;
    private long waitingMinutes;
    private int wrongOtpAttempts;

    private Location currentLegStart;
    private Location currentDrop;
    private double legsDistanceKm;
    private boolean destinationChanged;
    private boolean endedEarly;

    private FareReceipt receipt;
    private PaymentMethod paidByMethod;
    private CancellationReason cancellationReason;
    private Money cancellationFee = Money.ZERO;
    private boolean customerRated;
    private boolean captainRated;

    public Ride(RideRequest request, BigDecimal surgeMultiplier, FareEstimate fareEstimate, Random random) {
        this.id = "RIDE-" + (nextRideSeq++);
        this.request = Objects.requireNonNull(request, "RideRequest cannot be null");
        this.surgeMultiplier = Objects.requireNonNull(surgeMultiplier, "Surge multiplier cannot be null");
        this.fareEstimate = Objects.requireNonNull(fareEstimate, "Fare estimate cannot be null");
        Objects.requireNonNull(random, "Random instance cannot be null");
        this.otp = String.format("%04d", 1000 + random.nextInt(9000));
        this.status = RideStatus.REQUESTED;
        this.currentLegStart = request.getPickup();
        this.currentDrop = request.getDrop();
        this.timeline.add(new TimelineEntry(
                request.getRequestedAt(),
                RideStatus.REQUESTED,
                String.format("Booked %s from %s to %s (Surge %.1fx, Est %s)",
                        request.getVehicleType().getDisplayName(),
                        request.getPickup().getName(),
                        request.getDrop().getName(),
                        surgeMultiplier,
                        fareEstimate.getEstimatedTotalWithGst())
        ));
    }

    public String getId() { return id; }
    public RideRequest getRequest() { return request; }
    public BigDecimal getSurgeMultiplier() { return surgeMultiplier; }
    public FareEstimate getFareEstimate() { return fareEstimate; }
    public RideStatus getStatus() { return status; }
    public Captain getCaptain() { return captain; }
    public Set<String> getExcludedCaptainIds() { return Collections.unmodifiableSet(excludedCaptainIds); }
    public List<String> getOfferLog() { return Collections.unmodifiableList(offerLog); }
    public List<TimelineEntry> getTimeline() { return Collections.unmodifiableList(timeline); }
    public LocalDateTime getAssignedAt() { return assignedAt; }
    public LocalDateTime getExpectedArrivalAt() { return expectedArrivalAt; }
    public LocalDateTime getArrivedAt() { return arrivedAt; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getExpectedDropAt() { return expectedDropAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public long getWaitingMinutes() { return waitingMinutes; }
    public int getWrongOtpAttempts() { return wrongOtpAttempts; }
    public Location getCurrentDrop() { return currentDrop; }
    public boolean isDestinationChanged() { return destinationChanged; }
    public boolean isEndedEarly() { return endedEarly; }
    public FareReceipt getReceipt() { return receipt; }
    public PaymentMethod getPaidByMethod() { return paidByMethod; }
    public CancellationReason getCancellationReason() { return cancellationReason; }
    public Money getCancellationFee() { return cancellationFee; }
    public boolean isCustomerRated() { return customerRated; }
    public boolean isCaptainRated() { return captainRated; }

    public String revealOtpTo(User requester) {
        if (requester == null || !requester.equals(request.getCustomer())) {
            throw new IllegalArgumentException("Only the ride's own customer may view the OTP");
        }
        return otp;
    }

    public void logOffer(String entry) {
        offerLog.add(entry);
    }

    public void markCaptainRejected(Captain captain) {
        excludedCaptainIds.add(captain.getId());
    }

    public void assignCaptain(Captain captain, LocalDateTime at, LocalDateTime eta) throws InvalidRideStatusException {
        Objects.requireNonNull(captain, "Captain cannot be null");
        Objects.requireNonNull(at, "Assignment time cannot be null");
        Objects.requireNonNull(eta, "ETA cannot be null");
        if (status != RideStatus.REQUESTED) {
            throw new InvalidRideStatusException("Cannot assign captain when ride is " + status);
        }
        if (captain.getVehicle().getType() != request.getVehicleType()) {
            throw new InvalidRideStatusException("Captain vehicle type mismatch: expected "
                    + request.getVehicleType() + ", got " + captain.getVehicle().getType());
        }
        this.captain = captain;
        this.assignedAt = at;
        this.expectedArrivalAt = eta;
        this.status = RideStatus.CAPTAIN_ASSIGNED;
        this.timeline.add(new TimelineEntry(at, RideStatus.CAPTAIN_ASSIGNED,
                "Assigned " + captain.getName() + " (" + captain.getVehicle().getRegistrationNumber()
                        + "), ETA " + Duration.between(at, eta).toMinutes() + " min"));
    }

    public void captainAbandonsAfterAssign(LocalDateTime at, String note) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Time cannot be null");
        if (status != RideStatus.CAPTAIN_ASSIGNED && status != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException("Captain cannot cancel from status " + status);
        }
        String captainName = captain.getName();
        excludedCaptainIds.add(captain.getId());
        this.captain = null;
        this.assignedAt = null;
        this.expectedArrivalAt = null;
        this.arrivedAt = null;
        this.status = RideStatus.REQUESTED;
        this.timeline.add(new TimelineEntry(at, RideStatus.REQUESTED,
                "Captain " + captainName + " cancelled (" + note + "); returned to matching"));
    }

    public void markArrived(LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Arrival time cannot be null");
        if (status != RideStatus.CAPTAIN_ASSIGNED) {
            throw new InvalidRideStatusException("Cannot mark arrived when ride is " + status);
        }
        if (at.isBefore(expectedArrivalAt)) {
            throw new InvalidRideStatusException("No teleporting: captain cannot arrive before ETA " + expectedArrivalAt);
        }
        if (!captain.getLocation().isWithinMeters(request.getPickup(), 100.0)) {
            throw new InvalidRideStatusException("Captain must be within 100 m of pickup before marking arrived");
        }
        this.arrivedAt = at;
        this.status = RideStatus.CAPTAIN_ARRIVED;
        this.timeline.add(new TimelineEntry(at, RideStatus.CAPTAIN_ARRIVED,
                "Captain arrived at " + request.getPickup().getName()));
    }

    public void start(String enteredOtp, LocalDateTime at, long estimatedTripMinutes)
            throws InvalidRideStatusException, InvalidOtpException {
        Objects.requireNonNull(at, "Start time cannot be null");
        if (status != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException("Cannot start ride from status " + status);
        }
        if (enteredOtp == null || !otp.equals(enteredOtp.trim())) {
            wrongOtpAttempts++;
            int attemptsLeft = 3 - wrongOtpAttempts;
            if (wrongOtpAttempts >= 3) {
                this.status = RideStatus.CANCELLED;
                this.cancellationReason = CancellationReason.OTP_FAILED;
                this.cancellationFee = Money.ZERO;
                this.timeline.add(new TimelineEntry(at, RideStatus.CANCELLED,
                        "Auto-cancelled after 3 incorrect OTP attempts (no fee)"));
                throw new InvalidOtpException("Incorrect OTP (3 attempts exhausted); ride auto-cancelled", 0);
            }
            this.timeline.add(new TimelineEntry(at, RideStatus.CAPTAIN_ARRIVED,
                    "Wrong OTP entered (attempt " + wrongOtpAttempts + " of 3)"));
            throw new InvalidOtpException("Invalid OTP entered. Attempts left: " + attemptsLeft, attemptsLeft);
        }

        this.waitingMinutes = Math.max(0L, Duration.between(arrivedAt, at).toMinutes());
        this.startedAt = at;
        this.expectedDropAt = at.plusMinutes(Math.max(1L, estimatedTripMinutes));
        this.currentLegStart = request.getPickup();
        this.currentDrop = request.getDrop();
        this.status = RideStatus.IN_PROGRESS;
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "OTP verified; trip started to " + currentDrop.getName()
                        + " (wait " + waitingMinutes + " min)"));
    }

    public Location changeDestination(Location newDrop, LocalDateTime at, long remainingMinutes)
            throws InvalidRideStatusException {
        Location currentPos = interpolateCurrentPosition(at);
        return changeDestination(currentPos, newDrop, at, remainingMinutes);
    }

    public Location changeDestination(Location currentPos, Location newDrop, LocalDateTime at, long remainingMinutes)
            throws InvalidRideStatusException {
        Objects.requireNonNull(currentPos, "Current position cannot be null");
        Objects.requireNonNull(newDrop, "New drop cannot be null");
        Objects.requireNonNull(at, "Time cannot be null");
        if (status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException("Destination can only be changed while IN_PROGRESS (current: " + status + ")");
        }
        if (destinationChanged) {
            throw new InvalidRideStatusException("Destination can only be changed once per ride");
        }
        this.legsDistanceKm += currentLegStart.distanceTo(currentPos);
        this.currentLegStart = currentPos;
        this.currentDrop = newDrop;
        this.destinationChanged = true;
        this.expectedDropAt = at.plusMinutes(Math.max(1L, remainingMinutes));
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "Destination changed at " + currentPos.getName() + " -> new drop: " + newDrop.getName()));
        return currentPos;
    }

    public Location endEarly(LocalDateTime at) throws InvalidRideStatusException {
        Location currentPos = interpolateCurrentPosition(at);
        return endEarly(currentPos, at);
    }

    public Location endEarly(Location currentPos, LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(currentPos, "Current position cannot be null");
        Objects.requireNonNull(at, "Time cannot be null");
        if (status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException("Can only end trip early while IN_PROGRESS (current: " + status + ")");
        }
        if (at.isBefore(startedAt)) {
            throw new InvalidRideStatusException("Cannot end ride before start time");
        }
        this.legsDistanceKm += currentLegStart.distanceTo(currentPos);
        this.currentLegStart = currentPos;
        this.currentDrop = currentPos;
        this.expectedDropAt = at;
        this.completedAt = at;
        this.endedEarly = true;
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "Trip ended early at " + currentPos.getName()));
        return currentPos;
    }

    public void reachDestination(LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Arrival time cannot be null");
        if (status != RideStatus.IN_PROGRESS) {
            throw new InvalidRideStatusException("Cannot reach destination when status is " + status);
        }
        if (at.isBefore(expectedDropAt)) {
            throw new InvalidRideStatusException("No teleporting: cannot finish before expected drop time " + expectedDropAt);
        }
        if (!endedEarly) {
            this.legsDistanceKm += currentLegStart.distanceTo(currentDrop);
            this.currentLegStart = currentDrop;
        }
        this.completedAt = at;
        this.timeline.add(new TimelineEntry(at, RideStatus.IN_PROGRESS,
                "Reached drop point " + currentDrop.getName()));
    }

    public void attachReceipt(FareReceipt receipt) throws InvalidRideStatusException {
        Objects.requireNonNull(receipt, "Receipt cannot be null");
        if (status != RideStatus.IN_PROGRESS && status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Receipt can only be attached when IN_PROGRESS or PAYMENT_PENDING");
        }
        this.receipt = receipt;
    }

    public void markPaymentPending(LocalDateTime at, String note) throws InvalidRideStatusException {
        Objects.requireNonNull(at, "Time cannot be null");
        if (status != RideStatus.IN_PROGRESS && status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Cannot mark PAYMENT_PENDING from status " + status);
        }
        this.status = RideStatus.PAYMENT_PENDING;
        this.timeline.add(new TimelineEntry(at, RideStatus.PAYMENT_PENDING, note));
    }

    public void complete(PaymentMethod method, LocalDateTime at) throws InvalidRideStatusException {
        Objects.requireNonNull(method, "Payment method cannot be null");
        Objects.requireNonNull(at, "Completion time cannot be null");
        if (status != RideStatus.IN_PROGRESS && status != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Cannot complete ride from status " + status);
        }
        if (receipt == null) {
            throw new InvalidRideStatusException("Fare receipt must be generated before completing the ride");
        }
        if (this.completedAt == null) {
            this.completedAt = at;
        }
        this.paidByMethod = method;
        this.status = RideStatus.COMPLETED;
        this.timeline.add(new TimelineEntry(at, RideStatus.COMPLETED,
                "Paid " + receipt.getTotal() + " via " + method.getLabel()));
    }

    public void cancel(CancellationReason reason, CancellationReason.Party party, Money fee, LocalDateTime at)
            throws InvalidRideStatusException {
        Objects.requireNonNull(reason, "Reason cannot be null");
        Objects.requireNonNull(party, "Party cannot be null");
        Objects.requireNonNull(fee, "Fee cannot be null");
        Objects.requireNonNull(at, "Cancellation time cannot be null");
        if (!status.canBeCancelled()) {
            throw new InvalidRideStatusException("Ride cannot be cancelled in status " + status);
        }
        if (!reason.isAllowedFor(party)) {
            throw new InvalidRideStatusException("Cancellation reason " + reason + " is not allowed for " + party);
        }
        this.cancellationReason = reason;
        this.cancellationFee = fee;
        this.status = RideStatus.CANCELLED;
        this.timeline.add(new TimelineEntry(at, RideStatus.CANCELLED,
                "Cancelled by " + party + " (" + reason + "), fee: " + fee));
    }

    public void markCustomerRated() throws InvalidRideStatusException {
        if (status != RideStatus.COMPLETED) {
            throw new InvalidRideStatusException("Only COMPLETED rides can be rated (status: " + status + ")");
        }
        if (customerRated) {
            throw new InvalidRideStatusException("Customer has already been rated for ride " + id);
        }
        this.customerRated = true;
    }

    public void markCaptainRated() throws InvalidRideStatusException {
        if (status != RideStatus.COMPLETED) {
            throw new InvalidRideStatusException("Only COMPLETED rides can be rated (status: " + status + ")");
        }
        if (captainRated) {
            throw new InvalidRideStatusException("Captain has already been rated for ride " + id);
        }
        this.captainRated = true;
    }

    public double actualDistanceKm() {
        return legsDistanceKm;
    }

    public long actualDurationMinutes() {
        if (startedAt == null || completedAt == null) {
            return 0L;
        }
        return Math.max(1L, Duration.between(startedAt, completedAt).toMinutes());
    }

    public Location estimateCurrentPosition(LocalDateTime at) {
        Objects.requireNonNull(at, "Time cannot be null");
        if (startedAt == null || expectedDropAt == null) {
            return currentLegStart;
        }
        long total = Math.max(1L, Duration.between(startedAt, expectedDropAt).toMinutes());
        long elapsed = Math.max(1L, Duration.between(startedAt, at).toMinutes());
        double fraction = Math.min(0.9, Math.max(0.1, (double) elapsed / total));
        return currentLegStart.pointTowards(currentDrop, fraction, "En-route near " + currentDrop.getName());
    }

    private Location interpolateCurrentPosition(LocalDateTime at) {
        return estimateCurrentPosition(at);
    }

    public String timelineAsText() {
        StringBuilder sb = new StringBuilder();
        sb.append("Timeline for ").append(id).append(":\n");
        for (TimelineEntry entry : timeline) {
            sb.append("  ").append(entry).append('\n');
        }
        return sb.toString();
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Ride other)) return false;
        return id.equals(other.id);
    }

    @Override
    public final int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return String.format("%s [%s -> %s | %s | %s]",
                id, request.getPickup().getName(), currentDrop.getName(),
                request.getVehicleType().getDisplayName(), status);
    }
}
