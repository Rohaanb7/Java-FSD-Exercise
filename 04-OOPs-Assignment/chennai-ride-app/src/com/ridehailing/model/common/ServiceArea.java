package com.ridehailing.model.common;

import com.ridehailing.exception.OutOfServiceAreaException;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

public final class ServiceArea {
    private static final double MIN_LAT = 12.80;
    private static final double MAX_LAT = 13.20;
    private static final double MIN_LON = 80.00;
    private static final double MAX_LON = 80.32;

    private static final double HOTSPOT_RADIUS_KM = 1.5;
    private static final double CONGESTED_RADIUS_KM = 3.0;

    private static final List<Location> HOTSPOTS = List.of(
            ChennaiPlaces.CHENNAI_CENTRAL,
            ChennaiPlaces.KOYAMBEDU,
            ChennaiPlaces.CHENNAI_AIRPORT
    );

    private static final List<Location> CONGESTED_ZONES = List.of(
            ChennaiPlaces.T_NAGAR,
            ChennaiPlaces.KOYAMBEDU,
            ChennaiPlaces.PERUNGUDI,
            ChennaiPlaces.SHOLINGANALLUR
    );

    private ServiceArea() {
    }

    public static boolean isInside(Location location) {
        Objects.requireNonNull(location, "Location cannot be null");
        double lat = location.getLatitude();
        double lon = location.getLongitude();
        return lat >= MIN_LAT && lat <= MAX_LAT && lon >= MIN_LON && lon <= MAX_LON;
    }

    public static void ensureInside(Location pickup, Location drop) throws OutOfServiceAreaException {
        if (!isInside(pickup)) {
            throw new OutOfServiceAreaException("Pickup location is outside Chennai Metro service area: " + pickup.getName());
        }
        if (!isInside(drop)) {
            throw new OutOfServiceAreaException("Drop location is outside Chennai Metro service area: " + drop.getName());
        }
    }

    public static boolean isHotspot(Location location) {
        Objects.requireNonNull(location, "Location cannot be null");
        return HOTSPOTS.stream().anyMatch(h -> h.isWithinKm(location, HOTSPOT_RADIUS_KM));
    }

    public static boolean isCongested(Location location) {
        Objects.requireNonNull(location, "Location cannot be null");
        return CONGESTED_ZONES.stream().anyMatch(z -> z.isWithinKm(location, CONGESTED_RADIUS_KM));
    }

    public static boolean isPeakHour(LocalDateTime dateTime) {
        Objects.requireNonNull(dateTime, "DateTime cannot be null");
        LocalTime t = dateTime.toLocalTime();
        boolean morningPeak = !t.isBefore(LocalTime.of(8, 0)) && t.isBefore(LocalTime.of(11, 0));
        boolean eveningPeak = !t.isBefore(LocalTime.of(17, 0)) && t.isBefore(LocalTime.of(21, 0));
        return morningPeak || eveningPeak;
    }

    public static boolean isNightTime(LocalDateTime dateTime) {
        Objects.requireNonNull(dateTime, "DateTime cannot be null");
        LocalTime t = dateTime.toLocalTime();
        return !t.isBefore(LocalTime.of(23, 0)) || t.isBefore(LocalTime.of(5, 0));
    }
}
