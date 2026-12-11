package com.ridehailing.service;

import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.vehicle.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class FareService {
    public static final double NEARBY_RADIUS_KM = 7.5;
    private static final BigDecimal MAX_SURGE = new BigDecimal("2.0");

    public Vehicle prototypeVehicle(VehicleType type) {
        return switch (type) {
            case BIKE -> new Bike("TN-01-AA-0001", "Prototype Bike");
            case AUTO -> new Auto("TN-01-AA-0002", "Prototype Auto");
            case CAB_ECONOMY -> new CabEconomy("TN-01-AA-0003", "Prototype Economy");
            case CAB_PREMIUM -> new CabPremium("TN-01-AA-0004", "Prototype Premium");
        };
    }

    public BigDecimal calculateSurge(LocalDateTime now, Location pickup, int openRequestsNearPickup, int freeCaptainsNearPickup) {
        Objects.requireNonNull(now, "Time cannot be null");
        Objects.requireNonNull(pickup, "Pickup cannot be null");
        BigDecimal surge = BigDecimal.ONE;
        if (ServiceArea.isPeakHour(now)) {
            surge = surge.add(new BigDecimal("0.1"));
            if (ServiceArea.isHotspot(pickup)) {
                surge = surge.add(new BigDecimal("0.3"));
            }
        }
        int demand = Math.max(0, openRequestsNearPickup) + 1;
        int supply = Math.max(0, freeCaptainsNearPickup);
        if (supply == 0) {
            surge = surge.add(new BigDecimal("0.5"));
        } else if (demand > supply) {
            BigDecimal diff = BigDecimal.valueOf(demand - supply);
            BigDecimal extra = new BigDecimal("0.25")
                    .multiply(diff)
                    .divide(BigDecimal.valueOf(supply), 6, RoundingMode.HALF_UP);
            surge = surge.add(extra);
        }
        BigDecimal rounded = surge.setScale(1, RoundingMode.HALF_UP);
        return rounded.compareTo(MAX_SURGE) > 0 ? MAX_SURGE : rounded;
    }

    public BigDecimal calculateSurge(LocalDateTime now, Location pickup, VehicleType type,
                                     List<Ride> activeRides, List<Captain> allCaptains) {
        int openNear = (int) activeRides.stream()
                .filter(r -> r.getStatus().isActive())
                .filter(r -> r.getRequest().getPickup().isWithinKm(pickup, NEARBY_RADIUS_KM))
                .count();
        int freeNear = (int) allCaptains.stream()
                .filter(c -> c.getStatus().canReceiveOffers())
                .filter(c -> c.getVehicle().getType() == type)
                .filter(c -> c.getFreeSince() == null || !c.getFreeSince().isAfter(now))
                .filter(c -> c.getLocation().isWithinKm(pickup, NEARBY_RADIUS_KM))
                .count();
        return calculateSurge(now, pickup, openNear, freeNear);
    }

    public FareEstimate estimateFor(Location pickup, Location drop, VehicleType type, LocalDateTime now,
                                    List<Ride> activeRides, List<Captain> allCaptains) {
        Vehicle vehicle = prototypeVehicle(type);
        double km = pickup.distanceTo(drop);
        boolean peak = ServiceArea.isPeakHour(now);
        boolean hotspot = ServiceArea.isHotspot(pickup);
        boolean congested = ServiceArea.isCongested(pickup) || ServiceArea.isCongested(drop);
        long etaMinutes = vehicle.travelMinutes(km, peak, congested);
        BigDecimal surge = calculateSurge(now, pickup, type, activeRides, allCaptains);
        boolean night = ServiceArea.isNightTime(now);

        FareReceipt preview = new FareReceipt(
                "ESTIMATE", vehicle, km, etaMinutes, 0L, surge, night, null, List.of());
        return new FareEstimate(
                type, km, etaMinutes, surge, preview.getTripFare(), preview.getTotal(),
                peak, hotspot, congested);
    }

    public List<FareEstimate> estimateAll(Location pickup, Location drop, LocalDateTime now,
                                          List<Ride> activeRides, List<Captain> allCaptains) {
        List<FareEstimate> estimates = new ArrayList<>();
        for (VehicleType type : VehicleType.values()) {
            estimates.add(estimateFor(pickup, drop, type, now, activeRides, allCaptains));
        }
        return estimates;
    }

    public FareReceipt generateReceipt(String rideId, Vehicle vehicle, double distanceKm, long durationMinutes,
                                       long waitingMinutes, BigDecimal surgeMultiplier, boolean nightRide,
                                       String couponCode, List<OutstandingFee> previousFees) {
        return new FareReceipt(
                rideId, vehicle, distanceKm, durationMinutes, waitingMinutes,
                surgeMultiplier, nightRide, couponCode, previousFees);
    }
}
