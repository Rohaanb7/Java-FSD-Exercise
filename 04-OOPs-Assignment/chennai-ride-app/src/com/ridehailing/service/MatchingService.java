package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.NoCaptainAvailableException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.CaptainStatus;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public class MatchingService {
    public static final double MATCH_RADIUS_KM = 7.5;
    public static final int MAX_REJECTIONS = 3;

    public String ineligibilityReason(Captain captain, Ride ride, LocalDateTime now) {
        Objects.requireNonNull(captain, "Captain cannot be null");
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(now, "Time cannot be null");

        if (captain.getStatus() == CaptainStatus.KYC_PENDING) {
            return "KYC pending";
        }
        if (captain.getStatus() == CaptainStatus.OFFLINE) {
            return "offline";
        }
        if (captain.getStatus() == CaptainStatus.ON_RIDE) {
            return "currently on another ride";
        }
        if (captain.getFreeSince() != null && captain.getFreeSince().isAfter(now)) {
            return "busy until " + captain.getFreeSince().toLocalTime();
        }
        if (captain.getVehicle().getType() != ride.getRequest().getVehicleType()) {
            return "drives " + captain.getVehicle().getType().getDisplayName()
                    + " instead of " + ride.getRequest().getVehicleType().getDisplayName();
        }
        Location pickup = ride.getRequest().getPickup();
        double dist = captain.getLocation().distanceTo(pickup);
        if (dist > MATCH_RADIUS_KM) {
            return String.format("too far (%.1f km at %s)", dist, captain.getLocation().getName());
        }
        if (ride.getRequest().getPaymentMethod() == PaymentMethod.CASH && captain.isBlockedForCash()) {
            return "blocked for cash rides (owes " + captain.getDuesOwed() + ")";
        }
        if (ride.getExcludedCaptainIds().contains(captain.getId())) {
            return "already rejected or cancelled this ride";
        }
        return null;
    }

    public Captain dispatch(Ride ride, List<Captain> allCaptains, LocalDateTime now)
            throws NoCaptainAvailableException, InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(allCaptains, "Captains list cannot be null");
        Objects.requireNonNull(now, "Time cannot be null");

        Location pickup = ride.getRequest().getPickup();
        double tripDistanceKm = pickup.distanceTo(ride.getRequest().getDrop());

        List<Captain> candidates = allCaptains.stream()
                .filter(c -> ineligibilityReason(c, ride, now) == null)
                .sorted(Comparator
                        .comparingDouble((Captain c) -> c.getLocation().distanceTo(pickup))
                        .thenComparing(Captain::getId))
                .toList();

        for (Captain c : allCaptains) {
            String reason = ineligibilityReason(c, ride, now);
            if (reason != null && c.getVehicle().getType() == ride.getRequest().getVehicleType()) {
                ride.logOffer(String.format("Skipped %s (%s): %s", c.getName(), c.getId(), reason));
            }
        }

        int rejections = 0;
        for (Captain candidate : candidates) {
            double distToPickup = candidate.getLocation().distanceTo(pickup);
            if (tripDistanceKm > candidate.getMaxPreferredTripKm()) {
                rejections++;
                candidate.recordOfferDeclined();
                ride.markCaptainRejected(candidate);
                ride.logOffer(String.format("Offered %s (%s, %.2f km away) -> REJECTED (trip %.1f km > preferred %.1f km)",
                        candidate.getName(), candidate.getId(), distToPickup,
                        tripDistanceKm, candidate.getMaxPreferredTripKm()));
                if (rejections >= MAX_REJECTIONS) {
                    break;
                }
                continue;
            }

            try {
                boolean peak = ServiceArea.isPeakHour(now);
                boolean congested = ServiceArea.isCongested(candidate.getLocation()) || ServiceArea.isCongested(pickup);
                long etaMinutes = candidate.getVehicle().travelMinutes(distToPickup, peak, congested);
                candidate.acceptRide(ride.getId(), now);
                ride.assignCaptain(candidate, now, now.plusMinutes(etaMinutes));
                ride.logOffer(String.format("Offered %s (%s, %.2f km away) -> ACCEPTED (ETA %d min)",
                        candidate.getName(), candidate.getId(), distToPickup, etaMinutes));
                return candidate;
            } catch (Exception ex) {
                ride.logOffer(String.format("Offer to %s failed: %s", candidate.getName(), ex.getMessage()));
            }
        }

        ride.cancel(CancellationReason.NO_CAPTAIN_AVAILABLE, CancellationReason.Party.SYSTEM, Money.ZERO, now);
        throw new NoCaptainAvailableException(
                "No eligible captain accepted " + ride.getId() + " (" + rejections + " rejections)");
    }
}
