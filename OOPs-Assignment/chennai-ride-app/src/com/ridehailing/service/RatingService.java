package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public class RatingService {

    private static final Comparator<Captain> LEADERBOARD_COMPARATOR = Comparator
            .comparingDouble(Captain::getAverageRating).reversed()
            .thenComparing(Comparator.comparingInt(Captain::getRatingCount).reversed())
            .thenComparing(Captain::getId);

    public void rateCaptain(Ride ride, int stars) throws InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        ride.markCaptainRated();
        ride.getCaptain().receiveRating(stars);
    }

    public void rateCustomer(Ride ride, int stars) throws InvalidRideStatusException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        ride.markCustomerRated();
        ride.getRequest().getCustomer().receiveRating(stars);
    }

    public void rateBothSides(Ride ride, int captainStars, int customerStars) throws InvalidRideStatusException {
        rateCaptain(ride, captainStars);
        rateCustomer(ride, customerStars);
    }

    public List<Captain> leaderboard(List<Captain> captains) {
        List<Captain> sorted = new ArrayList<>(Objects.requireNonNull(captains, "Captains list cannot be null"));
        sorted.sort(LEADERBOARD_COMPARATOR);
        return sorted;
    }

    public List<Captain> flaggedCaptains(List<Captain> captains) {
        return Objects.requireNonNull(captains, "Captains list cannot be null").stream()
                .filter(Captain::isFlagged)
                .toList();
    }
}
