package com.ridehailing.service;

import com.ridehailing.exception.*;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.ride.*;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.user.User;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.RideEvent;
import com.ridehailing.time.SimulatedClock;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

public class RideService {
    private static final double MIN_TRIP_KM = 0.5;
    private static final double MAX_TRIP_KM = 60.0;
    private static final double MAX_PICKUP_DISTANCE_KM = 1.0;
    private static final long FREE_CANCEL_MINUTES = 2L;
    private static final long NO_SHOW_WAIT_MINUTES = 5L;

    private final List<Ride> rides = new ArrayList<>();
    private final SimulatedClock clock;
    private final CaptainService captainService;
    private final FareService fareService;
    private final MatchingService matchingService;
    private final PaymentService paymentService;
    private final List<Notifier> notifiers;
    private final Random random;

    public RideService(SimulatedClock clock,
                       CaptainService captainService,
                       FareService fareService,
                       MatchingService matchingService,
                       PaymentService paymentService,
                       List<Notifier> notifiers,
                       Random random) {
        this.clock = Objects.requireNonNull(clock);
        this.captainService = Objects.requireNonNull(captainService);
        this.fareService = Objects.requireNonNull(fareService);
        this.matchingService = Objects.requireNonNull(matchingService);
        this.paymentService = Objects.requireNonNull(paymentService);
        this.notifiers = List.copyOf(Objects.requireNonNull(notifiers));
        this.random = Objects.requireNonNull(random);
    }

    public List<FareEstimate> estimateAll(Location pickup, Location drop) throws OutOfServiceAreaException {
        ServiceArea.ensureInside(pickup, drop);
        return fareService.estimateAll(pickup, drop, clock.now(), rides, captainService.findAll());
    }

    public Ride bookRide(Customer customer, Location pickup, Location drop,
                         VehicleType vehicleType, int passengers) throws RideHailingException {
        return bookRide(customer, pickup, drop, vehicleType, passengers, PaymentMethod.CASH);
    }

    public Ride bookRide(Customer customer, Location pickup, Location drop,
                         VehicleType vehicleType, int passengers, PaymentMethod paymentMethod)
            throws RideHailingException {
        return bookRide(customer, pickup, drop, vehicleType, passengers, paymentMethod, null);
    }

    public Ride bookRide(Customer customer, Location pickup, Location drop,
                         VehicleType vehicleType, int passengers, PaymentMethod paymentMethod,
                         String couponCode) throws RideHailingException {
        Objects.requireNonNull(customer, "Customer cannot be null");
        Objects.requireNonNull(pickup, "Pickup cannot be null");
        Objects.requireNonNull(drop, "Drop cannot be null");
        Objects.requireNonNull(vehicleType, "Vehicle type cannot be null");
        Objects.requireNonNull(paymentMethod, "Payment method cannot be null");

        ServiceArea.ensureInside(pickup, drop);

        double tripKm = pickup.distanceTo(drop);
        if (tripKm < MIN_TRIP_KM || tripKm > MAX_TRIP_KM) {
            throw new InvalidBookingException(String.format(
                    "Trip distance %.2f km must be between %.1f km and %.1f km",
                    tripKm, MIN_TRIP_KM, MAX_TRIP_KM));
        }

        for (Ride existing : customer.getRideHistory()) {
            if (existing.getStatus().isActive()) {
                throw new ActiveRideExistsException(
                        customer.getName() + " already has an active ride: " + existing.getId());
            }
            if (existing.getStatus() == RideStatus.PAYMENT_PENDING) {
                throw new PaymentPendingException(
                        customer.getName() + " has an unpaid ride (" + existing.getId() + ") pending payment");
            }
        }

        if (!vehicleType.canCarry(passengers)) {
            throw new InvalidBookingException(String.format(
                    "%s supports up to %d passenger(s); requested %d",
                    vehicleType.getDisplayName(), vehicleType.getSeats(), passengers));
        }

        double pickupOffset = customer.getLocation().distanceTo(pickup);
        if (pickupOffset > MAX_PICKUP_DISTANCE_KM) {
            throw new InvalidBookingException(String.format(
                    "Pickup point %s is %.2f km away from customer's current location (max 1.0 km)",
                    pickup.getName(), pickupOffset));
        }

        String normalizedCoupon = null;
        if (couponCode != null && !couponCode.isBlank()) {
            normalizedCoupon = couponCode.trim().toUpperCase(Locale.ROOT);
            if (!FareReceipt.FIRST_RIDE_COUPON.equals(normalizedCoupon)) {
                throw new InvalidBookingException("Unknown coupon code: " + couponCode);
            }
            if (customer.hasUsedCoupon(normalizedCoupon)) {
                throw new InvalidBookingException("Coupon " + normalizedCoupon + " has already been used by " + customer.getName());
            }
        }

        LocalDateTime now = clock.now();
        FareEstimate estimate = fareService.estimateFor(
                pickup, drop, vehicleType, now, rides, captainService.findAll());
        BigDecimal surge = estimate.getSurgeMultiplier();

        RideRequest req = new RideRequest(customer, pickup, drop, vehicleType, passengers,
                paymentMethod, normalizedCoupon, now);
        Ride ride = new Ride(req, surge, estimate, random);
        rides.add(ride);
        customer.addRideToHistory(ride);

        notifyAllHandlers(customer, RideEvent.RIDE_BOOKED,
                ride.getId() + " requested from " + pickup.getName() + " to " + drop.getName());
        return ride;
    }

    public Captain dispatch(Ride ride) throws NoCaptainAvailableException, InvalidRideStatusException {
        try {
            Captain assigned = matchingService.dispatch(ride, captainService.findAll(), clock.now());
            notifyAllHandlers(ride.getRequest().getCustomer(), RideEvent.CAPTAIN_ASSIGNED,
                    String.format("%s (%s) assigned for %s", assigned.getName(),
                            assigned.getVehicle().getRegistrationNumber(), ride.getId()));
            notifyAllHandlers(assigned, RideEvent.CAPTAIN_ASSIGNED,
                    String.format("Assigned %s pickup at %s", ride.getId(), ride.getRequest().getPickup().getName()));
            return assigned;
        } catch (NoCaptainAvailableException ex) {
            notifyAllHandlers(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                    ride.getId() + " cancelled: no captain available");
            throw ex;
        }
    }

    public void captainArrives(Ride ride) throws InvalidRideStatusException {
        LocalDateTime now = clock.now();
        Captain captain = ride.getCaptain();
        if (captain == null) {
            throw new InvalidRideStatusException("No captain assigned to ride " + ride.getId());
        }
        captain.reachPickup(ride.getRequest().getPickup());
        ride.markArrived(now);
        notifyAllHandlers(ride.getRequest().getCustomer(), RideEvent.CAPTAIN_ARRIVED,
                captain.getName() + " has arrived at " + ride.getRequest().getPickup().getName());
    }

    public void startRide(Ride ride, String enteredOtp) throws InvalidRideStatusException, InvalidOtpException {
        LocalDateTime now = clock.now();
        double distanceKm = ride.getRequest().getPickup().distanceTo(ride.getCurrentDrop());
        boolean peak = ServiceArea.isPeakHour(now);
        boolean congested = ServiceArea.isCongested(ride.getRequest().getPickup())
                || ServiceArea.isCongested(ride.getCurrentDrop());
        long estimatedMinutes = ride.getCaptain().getVehicle().travelMinutes(distanceKm, peak, congested);

        try {
            ride.start(enteredOtp, now, estimatedMinutes);
            ride.getRequest().getCustomer().updateLocation(ride.getRequest().getPickup());
            notifyAllHandlers(ride.getRequest().getCustomer(), RideEvent.RIDE_STARTED,
                    ride.getId() + " started towards " + ride.getCurrentDrop().getName());
            notifyAllHandlers(ride.getCaptain(), RideEvent.RIDE_STARTED,
                    ride.getId() + " trip started");
        } catch (InvalidOtpException ex) {
            if (ex.getAttemptsLeft() == 0 && ride.getStatus() == RideStatus.CANCELLED) {
                ride.getCaptain().releaseFromRide(ride.getRequest().getPickup(), now);
                notifyAllHandlers(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                        ride.getId() + " auto-cancelled due to 3 invalid OTP attempts (no fee)");
                notifyAllHandlers(ride.getCaptain(), RideEvent.RIDE_CANCELLED,
                        ride.getId() + " cancelled due to OTP failure");
            }
            throw ex;
        }
    }

    public void changeDestination(Ride ride, Location newDrop) throws RideHailingException {
        ServiceArea.ensureInside(ride.getRequest().getPickup(), newDrop);
        LocalDateTime now = clock.now();
        boolean peak = ServiceArea.isPeakHour(now);
        Location currentPos = ride.estimateCurrentPosition(now);
        double remainingKm = Math.max(0.5, currentPos.distanceTo(newDrop));
        boolean congested = ServiceArea.isCongested(currentPos) || ServiceArea.isCongested(newDrop);
        long remMinutes = ride.getCaptain().getVehicle().travelMinutes(remainingKm, peak, congested);

        ride.changeDestination(currentPos, newDrop, now, remMinutes);
        ride.getCaptain().updateMidTripLocation(currentPos);
        ride.getRequest().getCustomer().updateLocation(currentPos);
        notifyAllHandlers(ride.getRequest().getCustomer(), RideEvent.DESTINATION_CHANGED,
                String.format("%s destination changed to %s (~%d min remaining)",
                        ride.getId(), newDrop.getName(), remMinutes));
        notifyAllHandlers(ride.getCaptain(), RideEvent.DESTINATION_CHANGED,
                ride.getId() + " destination updated to " + newDrop.getName());
    }

    public FareReceipt endEarly(Ride ride) throws RideHailingException {
        LocalDateTime now = clock.now();
        Location endPoint = ride.endEarly(now);
        ride.getCaptain().finishRide(endPoint, now);
        ride.getRequest().getCustomer().updateLocation(endPoint);

        FareReceipt receipt = buildAndAttachReceipt(ride);
        notifyAllHandlers(ride.getRequest().getCustomer(), RideEvent.RIDE_ENDED_EARLY,
                String.format("%s ended early at %s (%.2f km)", ride.getId(), endPoint.getName(), ride.actualDistanceKm()));
        collectPayment(ride, ride.getRequest().getPaymentMethod());
        return receipt;
    }

    public FareReceipt completeTripAndPay(Ride ride) throws RideHailingException {
        LocalDateTime now = clock.now();
        ride.reachDestination(now);
        ride.getCaptain().finishRide(ride.getCurrentDrop(), now);
        ride.getRequest().getCustomer().updateLocation(ride.getCurrentDrop());

        FareReceipt receipt = buildAndAttachReceipt(ride);
        collectPayment(ride, ride.getRequest().getPaymentMethod());
        return receipt;
    }

    public PaymentStatus retryPayment(Ride ride, PaymentMethod method) throws RideHailingException {
        Objects.requireNonNull(method, "Payment method cannot be null");
        if (ride.getStatus() == RideStatus.COMPLETED) {
            throw new InvalidRideStatusException("Completed ride " + ride.getId() + " cannot be paid twice");
        }
        if (ride.getStatus() != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Retry payment allowed only when PAYMENT_PENDING (current: " + ride.getStatus() + ")");
        }
        LocalDateTime now = clock.now();
        Payable payable = paymentService.createPayable(ride.getRequest().getCustomer(), method, now);
        return paymentService.processPayment(ride, payable, now, notifiers);
    }

    public PaymentStatus collectPayment(Ride ride, PaymentMethod method) throws RideHailingException {
        LocalDateTime now = clock.now();
        Payable payable = paymentService.createPayable(ride.getRequest().getCustomer(), method, now);
        return paymentService.processPayment(ride, payable, now, notifiers);
    }

    public FareReceipt completeTripAndCollect(Ride ride) throws RideHailingException {
        LocalDateTime now = clock.now();
        ride.reachDestination(now);
        ride.getCaptain().finishRide(ride.getCurrentDrop(), now);
        ride.getRequest().getCustomer().updateLocation(ride.getCurrentDrop());
        return buildAndAttachReceipt(ride);
    }

    private FareReceipt buildAndAttachReceipt(Ride ride) throws InvalidRideStatusException {
        Customer customer = ride.getRequest().getCustomer();
        List<OutstandingFee> clearedFees = customer.consumeOutstandingFees();
        String coupon = ride.getRequest().getCouponCode();
        boolean night = ServiceArea.isNightTime(ride.getStartedAt());

        FareReceipt receipt = fareService.generateReceipt(
                ride.getId(),
                ride.getCaptain().getVehicle(),
                ride.actualDistanceKm(),
                ride.actualDurationMinutes(),
                ride.getWaitingMinutes(),
                ride.getSurgeMultiplier(),
                night,
                coupon,
                clearedFees
        );
        if (!receipt.getCouponDiscount().isZero() && coupon != null) {
            customer.markCouponUsed(coupon);
        }
        ride.attachReceipt(receipt);
        return receipt;
    }

    public Money cancelByCustomer(Ride ride) throws InvalidRideStatusException {
        LocalDateTime now = clock.now();
        RideStatus current = ride.getStatus();
        if (!current.canBeCancelled()) {
            throw new InvalidRideStatusException("Cannot cancel ride in status " + current);
        }

        Money fee = Money.ZERO;
        Captain assignedCaptain = ride.getCaptain();
        if (current == RideStatus.CAPTAIN_ARRIVED) {
            fee = ride.getRequest().getVehicleType().getLateCancelFee();
        } else if (current == RideStatus.CAPTAIN_ASSIGNED) {
            long minsSinceAssign = Duration.between(ride.getAssignedAt(), now).toMinutes();
            if (minsSinceAssign > FREE_CANCEL_MINUTES) {
                fee = ride.getRequest().getVehicleType().getLateCancelFee();
            }
        }

        ride.cancel(CancellationReason.CUSTOMER_CHANGED_PLANS, CancellationReason.Party.CUSTOMER, fee, now);
        if (assignedCaptain != null) {
            assignedCaptain.releaseFromRide(assignedCaptain.getLocation(), now);
            notifyAllHandlers(assignedCaptain, RideEvent.RIDE_CANCELLED,
                    ride.getId() + " cancelled by customer (fee: " + fee + ")");
        }
        if (!fee.isZero()) {
            ride.getRequest().getCustomer().addOutstandingFee(
                    new OutstandingFee(ride.getId(), fee, assignedCaptain,
                            CancellationReason.CUSTOMER_CHANGED_PLANS, now));
        }
        notifyAllHandlers(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                ride.getId() + " cancelled by customer (deferred fee: " + fee + ")");
        return fee;
    }

    public Money cancelNoShow(Ride ride) throws InvalidRideStatusException {
        LocalDateTime now = clock.now();
        if (ride.getStatus() != RideStatus.CAPTAIN_ARRIVED) {
            throw new InvalidRideStatusException("No-show cancel allowed only after captain arrives");
        }
        long waited = Duration.between(ride.getArrivedAt(), now).toMinutes();
        if (waited < NO_SHOW_WAIT_MINUTES) {
            throw new InvalidRideStatusException(
                    "Captain must wait at least 5 minutes before marking no-show (waited " + waited + " min)");
        }

        Captain captain = ride.getCaptain();
        Money fee = ride.getRequest().getVehicleType().getNoShowFee();
        ride.cancel(CancellationReason.CUSTOMER_NO_SHOW, CancellationReason.Party.CAPTAIN, fee, now);
        captain.releaseFromRide(ride.getRequest().getPickup(), now);

        ride.getRequest().getCustomer().addOutstandingFee(
                new OutstandingFee(ride.getId(), fee, captain, CancellationReason.CUSTOMER_NO_SHOW, now));

        notifyAllHandlers(ride.getRequest().getCustomer(), RideEvent.RIDE_CANCELLED,
                ride.getId() + " cancelled as NO-SHOW (deferred fee: " + fee + ")");
        notifyAllHandlers(captain, RideEvent.RIDE_CANCELLED,
                ride.getId() + " customer no-show recorded (compensation pending next customer ride)");
        return fee;
    }

    public Captain cancelByCaptainAndRematch(Ride ride, String reason)
            throws InvalidRideStatusException, NoCaptainAvailableException {
        LocalDateTime now = clock.now();
        Captain oldCaptain = ride.getCaptain();
        if (oldCaptain == null) {
            throw new InvalidRideStatusException("No captain assigned to ride " + ride.getId());
        }
        oldCaptain.releaseFromRide(oldCaptain.getLocation(), now);
        ride.captainAbandonsAfterAssign(now, reason);
        return dispatch(ride);
    }

    public List<Ride> getAllRides() {
        return Collections.unmodifiableList(rides);
    }

    private void notifyAllHandlers(User recipient, RideEvent event, String message) {
        if (recipient == null) return;
        for (Notifier notifier : notifiers) {
            if (notifier.handles(event)) {
                notifier.notify(recipient, event, message);
            }
        }
    }
}
