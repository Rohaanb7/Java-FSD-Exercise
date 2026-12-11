package com.ridehailing.model.user;

import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.Vehicle;

import java.time.LocalDateTime;
import java.util.Objects;

public class Captain extends User {
    public static final Money CASH_DUES_LIMIT = Money.of(500);
    private static int nextCaptainSeq = 2001;

    private final Vehicle vehicle;
    private CaptainStatus status;
    private final double maxPreferredTripKm;
    private Money duesOwed;
    private LocalDateTime freeSince;
    private String currentRideId;
    private int offersReceived;
    private int offersAccepted;

    public Captain(String name, String phone, Location location, Vehicle vehicle) {
        this(name, phone, location, vehicle, 60.0);
    }

    public Captain(String name, String phone, Location location, Vehicle vehicle, double maxPreferredTripKm) {
        this(name, phone, location, vehicle, maxPreferredTripKm, 0, 0, Money.ZERO, false);
    }

    public Captain(String name, String phone, Location location, Vehicle vehicle,
                   double maxPreferredTripKm, int pastRatingCount, int pastRatingTotal,
                   Money openingDues, boolean kycVerified) {
        super("CAP-" + (nextCaptainSeq++), name, phone, location, pastRatingCount, pastRatingTotal);
        this.vehicle = Objects.requireNonNull(vehicle, "Vehicle is required for a Captain");
        if (maxPreferredTripKm <= 0) {
            throw new IllegalArgumentException("Max preferred trip km must be positive");
        }
        this.maxPreferredTripKm = maxPreferredTripKm;
        this.duesOwed = Objects.requireNonNull(openingDues, "Opening dues cannot be null");
        this.status = kycVerified ? CaptainStatus.OFFLINE : CaptainStatus.KYC_PENDING;
    }

    @Override
    public String getRole() {
        return "Captain";
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public CaptainStatus getStatus() {
        return status;
    }

    public double getMaxPreferredTripKm() {
        return maxPreferredTripKm;
    }

    public Money getDuesOwed() {
        return duesOwed;
    }

    public LocalDateTime getFreeSince() {
        return freeSince;
    }

    public String getCurrentRideId() {
        return currentRideId;
    }

    public int getOffersReceived() {
        return offersReceived;
    }

    public int getOffersAccepted() {
        return offersAccepted;
    }

    public void verifyKyc() {
        if (status != CaptainStatus.KYC_PENDING) {
            throw new IllegalStateException("KYC can only be verified when status is KYC_PENDING (current: " + status + ")");
        }
        status = CaptainStatus.OFFLINE;
    }

    public void goOnline(Location location, LocalDateTime time) throws CaptainNotEligibleException {
        Objects.requireNonNull(location, "Location cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");
        if (status != CaptainStatus.OFFLINE) {
            throw new CaptainNotEligibleException(
                    "Captain " + getName() + " cannot go online from status " + status);
        }
        moveTo(location);
        this.freeSince = time;
        this.status = CaptainStatus.AVAILABLE;
    }

    public void goOffline() throws CaptainBusyException {
        if (status == CaptainStatus.ON_RIDE) {
            throw new CaptainBusyException("Captain " + getName() + " cannot go offline while on ride " + currentRideId);
        }
        if (status == CaptainStatus.KYC_PENDING) {
            throw new CaptainBusyException("Captain " + getName() + " has not completed KYC yet");
        }
        this.status = CaptainStatus.OFFLINE;
    }

    public void acceptRide(String rideId, LocalDateTime time) throws CaptainBusyException {
        Objects.requireNonNull(rideId, "Ride ID cannot be null");
        Objects.requireNonNull(time, "Time cannot be null");
        this.offersReceived++;
        if (status != CaptainStatus.AVAILABLE) {
            throw new CaptainBusyException("Captain " + getName() + " is not AVAILABLE (status: " + status + ")");
        }
        this.offersAccepted++;
        this.currentRideId = rideId;
        this.status = CaptainStatus.ON_RIDE;
    }

    public void recordOfferDeclined() {
        this.offersReceived++;
    }

    public void reachPickup(Location pickup) {
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("Captain " + getName() + " is not ON_RIDE");
        }
        moveTo(pickup);
    }

    public void updateMidTripLocation(Location currentLocation) {
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("Captain " + getName() + " is not ON_RIDE");
        }
        moveTo(currentLocation);
    }

    public void finishRide(Location drop, LocalDateTime time) {
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("Captain " + getName() + " cannot finish ride when status is " + status);
        }
        Objects.requireNonNull(time, "Finish time cannot be null");
        moveTo(drop);
        this.currentRideId = null;
        this.freeSince = time;
        this.status = CaptainStatus.AVAILABLE;
    }

    public void releaseFromRide(Location currentLocation, LocalDateTime time) {
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException("Captain " + getName() + " is not ON_RIDE");
        }
        moveTo(currentLocation);
        this.currentRideId = null;
        this.freeSince = Objects.requireNonNull(time, "Time cannot be null");
        this.status = CaptainStatus.AVAILABLE;
    }

    public void addDues(Money amount) {
        Objects.requireNonNull(amount, "Dues amount cannot be null");
        this.duesOwed = this.duesOwed.plus(amount);
    }

    public Money settleDues() {
        Money settled = this.duesOwed;
        this.duesOwed = Money.ZERO;
        return settled;
    }

    public boolean isBlockedForCash() {
        return duesOwed.isGreaterThan(CASH_DUES_LIMIT);
    }

    public boolean isFlagged() {
        return getRatingCount() >= 5 && getAverageRating() < 4.0;
    }

    public double getAcceptanceRatePercent() {
        return offersReceived == 0 ? 0.0 : (offersAccepted * 100.0) / offersReceived;
    }

    @Override
    public String toString() {
        return String.format("%s | %s | %s | Dues: %s | Acceptance: %.0f%%",
                super.toString(), vehicle, status, duesOwed, getAcceptanceRatePercent());
    }
}
