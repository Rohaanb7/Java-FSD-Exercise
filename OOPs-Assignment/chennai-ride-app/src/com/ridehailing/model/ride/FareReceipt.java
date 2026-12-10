package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.Vehicle;
import com.ridehailing.model.vehicle.VehicleType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public final class FareReceipt {
    public static final int GST_PERCENT = 5;
    public static final int NIGHT_SURCHARGE_PERCENT = 20;
    public static final String FIRST_RIDE_COUPON = "FIRSTRIDE";
    private static final Money COUPON_DISCOUNT = Money.of(50);
    private static final Money COUPON_MIN_TRIP_FARE = Money.of(100);

    private final String rideId;
    private final VehicleType vehicleType;
    private final double distanceKm;
    private final long durationMinutes;
    private final long waitingMinutes;
    private final BigDecimal surgeMultiplier;
    private final boolean nightRide;
    private final Money baseFare;
    private final Money distanceFare;
    private final Money timeFare;
    private final Money fareBeforeSurge;
    private final Money waitingCharge;
    private final Money surgeCharge;
    private final Money nightCharge;
    private final Money tripFare;
    private final String couponCode;
    private final Money couponDiscount;
    private final List<OutstandingFee> previousFeeDetails;
    private final Money previousFees;
    private final Money subtotal;
    private final Money gst;
    private final Money total;

    public FareReceipt(String rideId, Vehicle vehicle, double distanceKm, long durationMinutes,
                       long waitingMinutes, BigDecimal surgeMultiplier, boolean nightRide,
                       String couponCode, List<OutstandingFee> previousFeeDetails) {
        this.rideId = Objects.requireNonNull(rideId, "Ride ID cannot be null");
        Objects.requireNonNull(vehicle, "Vehicle cannot be null");
        if (distanceKm < 0 || durationMinutes < 0 || waitingMinutes < 0) {
            throw new IllegalArgumentException("Distance and durations cannot be negative");
        }
        Objects.requireNonNull(surgeMultiplier, "Surge multiplier cannot be null");
        if (surgeMultiplier.compareTo(BigDecimal.ONE) < 0) {
            throw new IllegalArgumentException("Surge multiplier cannot be less than 1.0");
        }

        this.vehicleType = vehicle.getType();
        this.distanceKm = distanceKm;
        this.durationMinutes = durationMinutes;
        this.waitingMinutes = waitingMinutes;
        this.surgeMultiplier = surgeMultiplier;
        this.nightRide = nightRide;

        this.baseFare = vehicle.baseFare();
        this.distanceFare = vehicle.perKmRate().times(distanceKm);
        this.timeFare = vehicle.perMinuteRate().times(durationMinutes);
        this.fareBeforeSurge = vehicle.calculateBaseFare(distanceKm, durationMinutes);

        long chargeableWait = Math.max(0L, waitingMinutes - 3L);
        this.waitingCharge = Money.of(chargeableWait);

        BigDecimal surgeDelta = surgeMultiplier.subtract(BigDecimal.ONE);
        this.surgeCharge = this.fareBeforeSurge.times(surgeDelta);

        this.nightCharge = nightRide
                ? this.fareBeforeSurge.plus(this.surgeCharge).percent(NIGHT_SURCHARGE_PERCENT)
                : Money.ZERO;

        this.tripFare = this.fareBeforeSurge
                .plus(this.waitingCharge)
                .plus(this.surgeCharge)
                .plus(this.nightCharge);

        this.couponCode = couponCode;
        if (couponCode != null && FIRST_RIDE_COUPON.equalsIgnoreCase(couponCode.trim())
                && !this.tripFare.isLessThan(COUPON_MIN_TRIP_FARE)) {
            Money afterRawDiscount = this.tripFare.minus(Money.min(this.tripFare, COUPON_DISCOUNT));
            Money floored = Money.max(vehicle.minimumFare(), afterRawDiscount);
            this.couponDiscount = this.tripFare.minus(floored);
        } else {
            this.couponDiscount = Money.ZERO;
        }

        this.previousFeeDetails = previousFeeDetails == null ? List.of() : List.copyOf(previousFeeDetails);
        Money feeSum = Money.ZERO;
        for (OutstandingFee fee : this.previousFeeDetails) {
            feeSum = feeSum.plus(fee.getAmount());
        }
        this.previousFees = feeSum;

        this.subtotal = this.tripFare.minus(this.couponDiscount).plus(this.previousFees);
        this.gst = this.subtotal.percent(GST_PERCENT);
        this.total = this.subtotal.plus(this.gst);
    }

    public String getRideId() { return rideId; }
    public VehicleType getVehicleType() { return vehicleType; }
    public double getDistanceKm() { return distanceKm; }
    public long getDurationMinutes() { return durationMinutes; }
    public long getWaitingMinutes() { return waitingMinutes; }
    public BigDecimal getSurgeMultiplier() { return surgeMultiplier; }
    public boolean isNightRide() { return nightRide; }
    public Money getBaseFare() { return baseFare; }
    public Money getDistanceFare() { return distanceFare; }
    public Money getTimeFare() { return timeFare; }
    public Money getFareBeforeSurge() { return fareBeforeSurge; }
    public Money getWaitingCharge() { return waitingCharge; }
    public Money getSurgeCharge() { return surgeCharge; }
    public Money getNightCharge() { return nightCharge; }
    public Money getTripFare() { return tripFare; }
    public String getCouponCode() { return couponCode; }
    public Money getCouponDiscount() { return couponDiscount; }
    public List<OutstandingFee> getPreviousFeeDetails() { return previousFeeDetails; }
    public Money getPreviousFees() { return previousFees; }
    public Money getSubtotal() { return subtotal; }
    public Money getGst() { return gst; }
    public Money getTotal() { return total; }

    public Money getNetRideFare() {
        return tripFare.minus(couponDiscount);
    }

    public String formatReceipt() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("---- Fare Receipt (%s | %s | %.2f km | %d min) ----%n",
                rideId, vehicleType.getDisplayName(), distanceKm, durationMinutes));
        sb.append(String.format("  Base + Distance + Time (min %s) : %s%n", vehicleType.getDisplayName(), fareBeforeSurge));
        sb.append(String.format("  Waiting (%d min, first 3 free)      : %s%n", waitingMinutes, waitingCharge));
        sb.append(String.format("  Surge (%.1fx)                        : %s%n", surgeMultiplier, surgeCharge));
        sb.append(String.format("  Night Charge (%s)                   : %s%n", nightRide ? "20%" : "0%", nightCharge));
        sb.append(String.format("  Trip Fare                           : %s%n", tripFare));
        if (!couponDiscount.isZero()) {
            sb.append(String.format("  Coupon (%-9s)                  : - %s%n", couponCode, couponDiscount));
        }
        if (!previousFees.isZero()) {
            sb.append(String.format("  Previous Cancellation/No-Show Fees  : %s%n", previousFees));
        }
        sb.append(String.format("  Subtotal                            : %s%n", subtotal));
        sb.append(String.format("  GST (%d%%)                            : %s%n", GST_PERCENT, gst));
        sb.append(String.format("  TOTAL                               : %s%n", total));
        sb.append("------------------------------------------------------------");
        return sb.toString();
    }
}
