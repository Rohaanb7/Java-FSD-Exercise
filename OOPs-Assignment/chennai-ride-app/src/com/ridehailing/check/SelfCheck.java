package com.ridehailing.check;

import com.ridehailing.exception.*;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.*;
import com.ridehailing.model.ride.*;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.*;
import com.ridehailing.notification.*;
import com.ridehailing.service.*;
import com.ridehailing.time.SimulatedClock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

public class SelfCheck {
    private int passed = 0;
    private int failed = 0;

    public static void main(String[] args) {
        new SelfCheck().runAll();
    }

    public boolean runAll() {
        System.out.println("\n================ RUNNING SELF-CHECK SUITE ================");

        // 1. Money rounding HALF_UP
        check("1. Money.of(\"10.005\") rounds to Rs. 10.01",
                Money.of("10.005").toString().equals("\u20B910.01"));

        // 2. Negative money throws IllegalArgumentException
        check("2. Money.of(10).minus(Money.of(20)) throws IllegalArgumentException",
                throwsType(IllegalArgumentException.class, () -> Money.of(10).minus(Money.of(20))));

        // 3. Invalid number plate rejected
        check("3. Non-TN plate throws IllegalArgumentException",
                throwsType(IllegalArgumentException.class, () -> new Bike("KA-01-AB-1234", "Splendor")));

        // 4. Bike minimum fare
        Bike testBike = new Bike("TN-09-AB-1234", "Splendor");
        check("4. Bike 1 km, 3 min hits minimum fare Rs. 25.00",
                testBike.calculateBaseFare(1.0, 3).equals(Money.of(25)));

        // 5. Worked Example 1: Day Cab Economy, 10 km, 25 min, no surge
        FareService fareService = new FareService();
        FareReceipt ex1 = fareService.generateReceipt(
                "EX-1", new CabEconomy("TN-09-AA-1111", "Dzire"),
                10.0, 25, 0, BigDecimal.ONE, false, null, List.of());
        check("5. Worked Example 1 subtotal 227.50, GST 11.38, total 238.88",
                ex1.getSubtotal().equals(Money.of("227.50"))
                        && ex1.getGst().equals(Money.of("11.38"))
                        && ex1.getTotal().equals(Money.of("238.88")));

        // 6. Worked Example 2 & 3: Night Auto, 8 km, 20 min, surge 1.2, 6 min wait, FIRSTRIDE, Rs. 25 no-show fee
        Captain noShowCaptain = new Captain("Lost Captain", "+91 98409 10001",
                ChennaiPlaces.EGMORE, new Auto("TN-09-BB-2222", "Bajaj RE"));
        noShowCaptain.verifyKyc();
        OutstandingFee ex2Fee = new OutstandingFee(
                "EX-OLD", Money.of(25), noShowCaptain, CancellationReason.CUSTOMER_NO_SHOW,
                LocalDateTime.of(2026, 12, 10, 22, 0));
        FareReceipt ex2 = fareService.generateReceipt(
                "EX-2", new Auto("TN-09-BB-2223", "Bajaj RE"),
                8.0, 20, 6, new BigDecimal("1.2"), true, "FIRSTRIDE", List.of(ex2Fee));
        check("6. Worked Example 2 total Rs. 178.00 (subtotal 169.52, GST 8.48)",
                ex2.getTripFare().equals(Money.of("194.52"))
                        && ex2.getCouponDiscount().equals(Money.of(50))
                        && ex2.getSubtotal().equals(Money.of("169.52"))
                        && ex2.getGst().equals(Money.of("8.48"))
                        && ex2.getTotal().equals(Money.of("178.00")));

        // Verify Worked Example 3 cash split & dues
        EarningsService ex3Earnings = new EarningsService();
        Captain rideCaptain = new Captain("Ride Captain", "+91 98409 10002",
                ChennaiPlaces.ADYAR, new Auto("TN-09-BB-2224", "Bajaj RE"));
        rideCaptain.verifyKyc();
        Customer ex3Customer = new Customer("Test Rider", "+91 98409 10003",
                ChennaiPlaces.ADYAR, "rider@upi");
        Ride ex3Ride = buildCompletedMockRide(ex3Customer, rideCaptain, ChennaiPlaces.ADYAR,
                ChennaiPlaces.VELACHERY, ex2);
        ex3Earnings.recordPayment(ex3Ride, PaymentMethod.CASH, LocalDateTime.of(2026, 12, 10, 23, 30));
        check("6b. Worked Example 3 splits cash (dues Rs. 62.38, books balanced)",
                rideCaptain.getDuesOwed().equals(Money.of("62.38"))
                        && ex3Earnings.getTotalCommission().equals(Money.of("33.90"))
                        && ex3Earnings.isBalanced());

        // 7. Surge: peak, hotspot, 4 open requests, 2 free captains => 1.8
        BigDecimal surge7 = fareService.calculateSurge(
                LocalDateTime.of(2026, 12, 10, 9, 0), ChennaiPlaces.CHENNAI_CENTRAL, 4, 2);
        check("7. Surge peak + hotspot + 4 open + 2 free => 1.8",
                surge7.compareTo(new BigDecimal("1.8")) == 0);

        // 8. Surge with 0 free captains at 3 PM => 1.5
        BigDecimal surge8 = fareService.calculateSurge(
                LocalDateTime.of(2026, 12, 10, 15, 0), ChennaiPlaces.EGMORE, 0, 0);
        check("8. Surge non-peak + 0 free captains => 1.5",
                surge8.compareTo(new BigDecimal("1.5")) == 0);

        // Prepare isolated RideService harness for behavioral checks 9-25
        SimulatedClock clock = new SimulatedClock(LocalDateTime.of(2026, 12, 10, 10, 0));
        Random rng = new Random(99L);
        CaptainService capSvc = new CaptainService();
        EarningsService earnSvc = new EarningsService();
        MatchingService matchSvc = new MatchingService();
        PaymentService paySvc = new PaymentService(earnSvc, rng);
        NotificationLog log = new NotificationLog();
        PushNotifier push = new PushNotifier(log, clock);
        SmsNotifier sms = new SmsNotifier(log, clock);
        WhatsAppNotifier whatsapp = new WhatsAppNotifier(log, clock);
        RideService rideSvc = new RideService(clock, capSvc, fareService, matchSvc, paySvc,
                List.of(push, sms, whatsapp), rng);

        Captain bikeCap = capSvc.register(new Captain("Test Biker", "+91 98409 10004",
                ChennaiPlaces.EGMORE, new Bike("TN-09-CC-3301", "Pulsar")));
        bikeCap.verifyKyc();
        try { bikeCap.goOnline(ChennaiPlaces.EGMORE, clock.now()); } catch (RideHailingException ignored) {}

        Captain cabCap = capSvc.register(new Captain("Test Cabby", "+91 98409 10005",
                ChennaiPlaces.EGMORE, new CabEconomy("TN-09-CC-3302", "Dzire")));
        cabCap.verifyKyc();
        try { cabCap.goOnline(ChennaiPlaces.EGMORE, clock.now()); } catch (RideHailingException ignored) {}

        Customer cus1 = new Customer("Customer One", "+91 98409 10006",
                ChennaiPlaces.EGMORE, "c1@okicici", Money.of(500));
        Customer cus2 = new Customer("Customer Two", "+91 98409 10007",
                ChennaiPlaces.EGMORE, "c2@okicici", Money.of(50));

        // 9. Booking with an active ride throws ActiveRideExistsException
        Ride activeRide = null;
        try {
            activeRide = rideSvc.bookRide(cus1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR, VehicleType.CAB_ECONOMY, 1);
        } catch (RideHailingException ignored) {}
        check("9. Booking while active ride exists throws ActiveRideExistsException",
                throwsType(ActiveRideExistsException.class, () ->
                        rideSvc.bookRide(cus1, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR, VehicleType.BIKE, 1)));

        // 10. 4 passengers on Auto throws InvalidBookingException
        check("10. 4 passengers on Auto throws InvalidBookingException",
                throwsType(InvalidBookingException.class, () ->
                        rideSvc.bookRide(cus2, ChennaiPlaces.EGMORE, ChennaiPlaces.T_NAGAR, VehicleType.AUTO, 4)));

        // 11. Calling start() while CAPTAIN_ASSIGNED throws InvalidRideStatusException
        Ride rideFor11 = activeRide;
        try {
            rideSvc.dispatch(rideFor11);
        } catch (RideHailingException ignored) {}
        check("11. Calling start() while CAPTAIN_ASSIGNED throws InvalidRideStatusException",
                throwsType(InvalidRideStatusException.class, () ->
                        rideFor11.start(rideFor11.revealOtpTo(cus1), clock.now(), 15)));

        // 12. Cancelling IN_PROGRESS ride throws InvalidRideStatusException
        try {
            clock.advanceMinutes(2);
            rideSvc.captainArrives(rideFor11);
            rideSvc.startRide(rideFor11, rideFor11.revealOtpTo(cus1));
        } catch (RideHailingException ignored) {}
        check("12. Cancelling IN_PROGRESS ride throws InvalidRideStatusException",
                throwsType(InvalidRideStatusException.class, () -> rideSvc.cancelByCustomer(rideFor11)));

        // 13. Third wrong OTP auto-cancels ride with OTP_FAILED and fee 0
        Ride otpRide = null;
        try {
            cus2.updateLocation(ChennaiPlaces.EGMORE);
            otpRide = rideSvc.bookRide(cus2, ChennaiPlaces.EGMORE, ChennaiPlaces.CHENNAI_CENTRAL, VehicleType.BIKE, 1);
            rideSvc.dispatch(otpRide);
            clock.advanceMinutes(5);
            rideSvc.captainArrives(otpRide);
            try { rideSvc.startRide(otpRide, "0001"); } catch (InvalidOtpException ignored) {}
            try { rideSvc.startRide(otpRide, "0002"); } catch (InvalidOtpException ignored) {}
            try { rideSvc.startRide(otpRide, "0003"); } catch (InvalidOtpException ignored) {}
        } catch (RideHailingException ignored) {}
        check("13. Third wrong OTP auto-cancels with OTP_FAILED and Rs. 0 fee",
                otpRide != null
                        && otpRide.getStatus() == RideStatus.CANCELLED
                        && otpRide.getCancellationReason() == CancellationReason.OTP_FAILED
                        && otpRide.getCancellationFee().isZero());

        // 14. Changing destination twice throws InvalidRideStatusException
        try {
            clock.advanceMinutes(3);
            rideSvc.changeDestination(rideFor11, ChennaiPlaces.GUINDY);
        } catch (RideHailingException ignored) {}
        check("14. Changing destination twice throws InvalidRideStatusException",
                throwsType(InvalidRideStatusException.class, () ->
                        rideSvc.changeDestination(rideFor11, ChennaiPlaces.ADYAR)));

        // Complete rideFor11 cleanly for later checks (and verify #17, #22)
        try {
            clock.advanceMinutes(25);
            rideSvc.completeTripAndPay(rideFor11);
        } catch (RideHailingException ignored) {}

        // 15. Customer cancels within 2 min -> fee Rs. 0
        Money cancelFee15 = Money.of(99);
        try {
            Customer cus3 = new Customer("Quick Canceller", "+91 98409 10008",
                    ChennaiPlaces.EGMORE, "c3@okaxis");
            Ride r15 = rideSvc.bookRide(cus3, ChennaiPlaces.EGMORE, ChennaiPlaces.CHENNAI_CENTRAL, VehicleType.BIKE, 1);
            rideSvc.dispatch(r15);
            clock.advanceMinutes(1);
            cancelFee15 = rideSvc.cancelByCustomer(r15);
        } catch (RideHailingException ignored) {}
        check("15. Customer cancel within 2 min incurs Rs. 0.00 fee",
                cancelFee15.isZero());

        // 16. Wallet Rs. 50 vs fare Rs. 238.88 throws InsufficientWalletBalanceException and keeps Rs. 50
        WalletPayment lowWallet = new WalletPayment(cus2);
        boolean threwLowWallet = throwsType(InsufficientWalletBalanceException.class,
                () -> lowWallet.pay(Money.of("238.88")));
        check("16. Wallet Rs. 50 vs Rs. 238.88 throws InsufficientWalletBalanceException; balance unchanged",
                threwLowWallet && cus2.getWalletBalance().equals(Money.of(50)));

        // 17. Paying COMPLETED ride again throws InvalidRideStatusException
        check("17. Paying a COMPLETED ride again throws InvalidRideStatusException",
                throwsType(InvalidRideStatusException.class,
                        () -> rideSvc.retryPayment(rideFor11, PaymentMethod.CASH)));

        // 18. Captain with Rs. 540 dues not eligible for cash ride
        Captain highDuesCap = new Captain("High Dues", "+91 98409 10009", ChennaiPlaces.EGMORE,
                new Bike("TN-09-CC-3309", "Access"), 60.0, 5, 22, Money.of(540), true);
        try { highDuesCap.goOnline(ChennaiPlaces.EGMORE, clock.now()); } catch (RideHailingException ignored) {}
        Ride cashSampleRide = new Ride(
                new RideRequest(cus1, ChennaiPlaces.EGMORE, ChennaiPlaces.CHENNAI_CENTRAL,
                        VehicleType.BIKE, 1, PaymentMethod.CASH, null, clock.now()),
                BigDecimal.ONE,
                fareService.estimateFor(ChennaiPlaces.EGMORE, ChennaiPlaces.CHENNAI_CENTRAL,
                        VehicleType.BIKE, clock.now(), List.of(), List.of(highDuesCap)),
                rng);
        String duesReason = matchSvc.ineligibilityReason(highDuesCap, cashSampleRide, clock.now());
        check("18. Captain with Rs. 540 dues is ineligible for cash ride",
                duesReason != null && duesReason.contains("blocked for cash"));

        // 19. Captain on a ride calls goOffline() -> CaptainBusyException
        Captain busyCap = new Captain("Busy Cap", "+91 98409 10010", ChennaiPlaces.EGMORE,
                new Bike("TN-09-CC-3310", "Dio"));
        busyCap.verifyKyc();
        try {
            busyCap.goOnline(ChennaiPlaces.EGMORE, clock.now());
            busyCap.acceptRide("TEST-RIDE", clock.now());
        } catch (RideHailingException ignored) {}
        check("19. Captain on a ride calling goOffline() throws CaptainBusyException",
                throwsType(CaptainBusyException.class, busyCap::goOffline));

        // 20. Rating a cancelled ride throws InvalidRideStatusException
        RatingService ratingSvc = new RatingService();
        Ride cancelledRef = otpRide;
        check("20. Rating a cancelled ride throws InvalidRideStatusException",
                throwsType(InvalidRideStatusException.class, () -> ratingSvc.rateCaptain(cancelledRef, 4)));

        // 21. SmsNotifier.handles(RIDE_STARTED) == false
        check("21. SmsNotifier.handles(RIDE_STARTED) is false",
                !sms.handles(RideEvent.RIDE_STARTED));

        // 22. Another customer asks for the OTP -> IllegalArgumentException
        check("22. Another customer requesting OTP throws IllegalArgumentException",
                throwsType(IllegalArgumentException.class, () -> rideFor11.revealOtpTo(cus2)));

        // 23. getRideHistory().add(...) throws UnsupportedOperationException
        check("23. customer.getRideHistory().add(...) throws UnsupportedOperationException",
                throwsType(UnsupportedOperationException.class, () -> cus1.getRideHistory().add(rideFor11)));

        // 24. Two Money.of(20) objects equal
        check("24. Money.of(20).equals(Money.of(\"20.00\")) is true",
                Money.of(20).equals(Money.of("20.00")));

        // 25. End of day books balanced
        check("25. EarningsService.isBalanced() is true", earnSvc.isBalanced());

        // Bonus 26-28: Multilevel Cab hierarchy + OutOfServiceArea + WhatsAppNotifier OCP
        CabPremium premCab = new CabPremium("TN-09-ZZ-9999", "Innova");
        check("26. CabPremium multilevel inheritance & speed override (42 km/h, luggage 4, AC)",
                premCab.averageSpeedKmph() == 42.0 && premCab.luggageCapacity() == 4
                        && premCab.hasAirConditioning() && premCab.toString().contains("TN-09-ZZ-9999"));

        Location outsideChennai = new Location("Mahabalipuram", 12.6208, 80.1945);
        check("27. Outside Chennai Metro throws OutOfServiceAreaException",
                throwsType(OutOfServiceAreaException.class, () ->
                        rideSvc.bookRide(cus1, ChennaiPlaces.EGMORE, outsideChennai, VehicleType.CAB_ECONOMY, 1)));

        check("28. WhatsAppNotifier handles RIDE_STARTED via Notifier interface (OCP)",
                whatsapp.handles(RideEvent.RIDE_STARTED));

        System.out.printf("Self-Check Summary: %d PASSED, %d FAILED (Total %d)%n",
                passed, failed, passed + failed);
        System.out.println("=========================================================");
        return failed == 0;
    }

    private Ride buildCompletedMockRide(Customer customer, Captain captain,
                                        Location pickup, Location drop, FareReceipt receipt) {
        RideRequest req = new RideRequest(customer, pickup, drop, captain.getVehicle().getType(),
                1, PaymentMethod.CASH, receipt.getCouponCode(), LocalDateTime.of(2026, 12, 10, 23, 0));
        FareEstimate est = new FareEstimate(captain.getVehicle().getType(), receipt.getDistanceKm(),
                receipt.getDurationMinutes(), receipt.getSurgeMultiplier(),
                receipt.getTripFare(), receipt.getTotal(), false, false, true);
        Ride mock = new Ride(req, receipt.getSurgeMultiplier(), est, new Random(1L));
        try {
            captain.goOnline(pickup, req.getRequestedAt());
            captain.acceptRide(mock.getId(), req.getRequestedAt());
            mock.assignCaptain(captain, req.getRequestedAt(), req.getRequestedAt().plusMinutes(1));
            mock.markArrived(req.getRequestedAt().plusMinutes(1));
            mock.start(mock.revealOtpTo(customer), req.getRequestedAt().plusMinutes(2), receipt.getDurationMinutes());
            mock.reachDestination(req.getRequestedAt().plusMinutes(2 + receipt.getDurationMinutes()));
            captain.finishRide(drop, req.getRequestedAt().plusMinutes(2 + receipt.getDurationMinutes()));
            mock.attachReceipt(receipt);
            mock.complete(PaymentMethod.CASH, req.getRequestedAt().plusMinutes(2 + receipt.getDurationMinutes()));
        } catch (RideHailingException e) {
            throw new AssertionError(e);
        }
        return mock;
    }

    private void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.printf("  [PASS] %s%n", name);
        } else {
            failed++;
            System.out.printf("  [FAIL] %s%n", name);
        }
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }

    private boolean throwsType(Class<? extends Throwable> expectedType, ThrowingAction action) {
        try {
            action.run();
            return false;
        } catch (Throwable t) {
            return expectedType.isInstance(t);
        }
    }
}
