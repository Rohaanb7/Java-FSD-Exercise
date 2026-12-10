package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.VehicleType;

import java.math.BigDecimal;
import java.util.Objects;

public final class FareEstimate {
    private final VehicleType vehicleType;
    private final double distanceKm;
    private final long estimatedMinutes;
    private final BigDecimal surgeMultiplier;
    private final Money estimatedTripFare;
    private final Money estimatedTotalWithGst;
    private final boolean peakHour;
    private final boolean hotspot;
    private final boolean congested;

    public FareEstimate(VehicleType vehicleType, double distanceKm, long estimatedMinutes,
                        BigDecimal surgeMultiplier, Money estimatedTripFare,
                        Money estimatedTotalWithGst, boolean peakHour,
                        boolean hotspot, boolean congested) {
        this.vehicleType = Objects.requireNonNull(vehicleType);
        this.distanceKm = distanceKm;
        this.estimatedMinutes = estimatedMinutes;
        this.surgeMultiplier = Objects.requireNonNull(surgeMultiplier);
        this.estimatedTripFare = Objects.requireNonNull(estimatedTripFare);
        this.estimatedTotalWithGst = Objects.requireNonNull(estimatedTotalWithGst);
        this.peakHour = peakHour;
        this.hotspot = hotspot;
        this.congested = congested;
    }

    public VehicleType getVehicleType() { return vehicleType; }
    public double getDistanceKm() { return distanceKm; }
    public long getEstimatedMinutes() { return estimatedMinutes; }
    public BigDecimal getSurgeMultiplier() { return surgeMultiplier; }
    public Money getEstimatedTripFare() { return estimatedTripFare; }
    public Money getEstimatedTotalWithGst() { return estimatedTotalWithGst; }
    public boolean isPeakHour() { return peakHour; }
    public boolean isHotspot() { return hotspot; }
    public boolean isCongested() { return congested; }

    @Override
    public String toString() {
        return String.format("%-12s | %.2f km | %2d min | Surge %.1fx | Est. Fare %s (incl. GST %s)",
                vehicleType.getDisplayName(), distanceKm, estimatedMinutes,
                surgeMultiplier, estimatedTripFare, estimatedTotalWithGst);
    }
}
