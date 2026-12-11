package com.ridehailing.app;

import com.ridehailing.check.SelfCheck;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.*;
import com.ridehailing.service.*;
import com.ridehailing.time.SimulatedClock;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;
import java.util.Scanner;

public class ChennaiRideApp {
    private static final long SIMULATION_SEED = 42L;

    public static void main(String[] args) {
        if (args.length > 0 && "--menu".equalsIgnoreCase(args[0])) {
            runInteractiveMenu();
            return;
        }
        runSimulatedDay();
        boolean checksOk = new SelfCheck().runAll();
        if (!checksOk) {
            System.exit(1);
        }
    }

    public static void runSimulatedDay() {
        SimulatedClock clock = new SimulatedClock(LocalDateTime.of(2026, 12, 10, 8, 30));
        Random random = new Random(SIMULATION_SEED);

        CustomerService customerService = new CustomerService();
        CaptainService captainService = new CaptainService();
        FareService fareService = new FareService();
        MatchingService matchingService = new MatchingService();
        EarningsService earningsService = new EarningsService();
        PaymentService paymentService = new PaymentService(earningsService, random);
        RatingService ratingService = new RatingService();
        NotificationLog notificationLog = new NotificationLog();

        List<Notifier> notifiers = List.of(
                new PushNotifier(notificationLog, clock),
                new SmsNotifier(notificationLog, clock),
                new WhatsAppNotifier(notificationLog, clock)
        );

        RideService rideService = new RideService(
                clock, captainService, fareService, matchingService, paymentService, notifiers, random);

        System.out.println("================================================================================");
        System.out.println("                     CHENNAI RIDE APP - SIMULATED DAY                           ");
        System.out.println("================================================================================");

        ChennaiWorld.SeededActors world;
        try {
            world = ChennaiWorld.seed(customerService, captainService, clock.now());
        } catch (RideHailingException ex) {
            System.out.println("Seed setup failure: " + ex.getMessage());
            return;
        }

        System.out.println("[08:30] Seeded " + customerService.findAll().size() + " customers and "
                + captainService.findAll().size() + " captains across Chennai.");
        System.out.println("  KYC Pending Captain: " + world.ganesanCabEcoKycPending().getName());
        System.out.println("  Short-Trip Captain : " + world.rameshCabEcoShortTrips().getName() + " (max 12 km)");
        System.out.println("  High-Dues Captain  : " + world.muruganAutoFlaggedAndHighDues().getName()
                + " (dues " + world.muruganAutoFlaggedAndHighDues().getDuesOwed() + ")");

        // 1. Fare estimates Egmore -> Tambaram at 09:10 AM
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 9, 10));
        System.out.println("\n--- [1] 09:10 AM Fare Estimates: Egmore -> Tambaram (Morning Peak) ---");
        try {
            List<FareEstimate> estimates = rideService.estimateAll(ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM);
            for (FareEstimate est : estimates) {
                System.out.println("  " + est);
            }
        } catch (RideHailingException ex) {
            System.out.println("Estimate error: " + ex.getMessage());
        }

        // 2. Happy path: Cab Economy Egmore -> Tambaram paid by Wallet
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 9, 15));
        System.out.println("\n--- [2] 09:15 AM Happy Path: Arun (Egmore -> Tambaram, Cab Economy, Wallet) ---");
        try {
            Ride ride2 = rideService.bookRide(world.arun(), ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM,
                    VehicleType.CAB_ECONOMY, 2, PaymentMethod.WALLET);
            rideService.dispatch(ride2);
            System.out.println("Offer Log:");
            ride2.getOfferLog().forEach(o -> System.out.println("  * " + o));

            clock.advanceTo(ride2.getExpectedArrivalAt());
            rideService.captainArrives(ride2);
            String otp2 = ride2.revealOtpTo(world.arun());
            clock.advanceMinutes(1);
            rideService.startRide(ride2, otp2);
            clock.advanceTo(ride2.getExpectedDropAt());
            FareReceipt rcp2 = rideService.completeTripAndPay(ride2);
            System.out.print(ride2.timelineAsText());
            System.out.println(rcp2.formatReceipt());
        } catch (RideHailingException | IllegalArgumentException ex) {
            System.out.println("Scenario 2 notice: " + ex.getMessage());
        }

        // 3. Rejections: Divya books long trip Egmore -> Chromepet (~18.4 km); Ramesh rejects, Deepak accepts
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 10, 50));
        System.out.println("\n--- [3] 10:50 AM Captain Rejection by Preferred Distance: Divya (Egmore -> Chromepet) ---");
        try {
            Ride ride3 = rideService.bookRide(world.divya(), ChennaiPlaces.EGMORE, ChennaiPlaces.CHROMEPET,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET);
            Captain assigned3 = rideService.dispatch(ride3);
            System.out.println("Assigned Captain after rejection: " + assigned3.getName());
            ride3.getOfferLog().forEach(o -> System.out.println("  * " + o));
            clock.advanceTo(ride3.getExpectedArrivalAt());
            rideService.captainArrives(ride3);
            rideService.startRide(ride3, ride3.revealOtpTo(world.divya()));
            clock.advanceTo(ride3.getExpectedDropAt());
            FareReceipt rcp3 = rideService.completeTripAndPay(ride3);
            System.out.println("Completed " + ride3.getId() + " | Total: " + rcp3.getTotal());
        } catch (RideHailingException | IllegalArgumentException ex) {
            System.out.println("Scenario 3 notice: " + ex.getMessage());
        }

        // 4. Late cancellation: customer cancels 4 minutes after assignment -> deferred fee on next ride
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 12, 0));
        System.out.println("\n--- [4] 12:00 PM Late Cancellation: Karthik cancels 4 min after assignment ---");
        try {
            Ride ride4 = rideService.bookRide(world.karthik(), ChennaiPlaces.KOYAMBEDU, ChennaiPlaces.ANNA_NAGAR,
                    VehicleType.BIKE, 1, PaymentMethod.WALLET);
            rideService.dispatch(ride4);
            clock.advanceMinutes(4);
            Money fee4 = rideService.cancelByCustomer(ride4);
            System.out.println("Cancelled " + ride4.getId() + " cleanly; deferred fee recorded: " + fee4
                    + " (Customer outstanding total: " + world.karthik().getOutstandingFeesTotal() + ")");
        } catch (RideHailingException ex) {
            System.out.println("Scenario 4 notice: " + ex.getMessage());
        }

        // 5. No-show: captain waits 6 min -> no-show cancel -> both deferred fees collected on Karthik's next ride
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 12, 15));
        System.out.println("\n--- [5] 12:15 PM No-Show & Deferred Fee Recovery: Karthik ---");
        try {
            Ride ride5a = rideService.bookRide(world.karthik(), ChennaiPlaces.KOYAMBEDU, ChennaiPlaces.CHENNAI_AIRPORT,
                    VehicleType.CAB_PREMIUM, 2, PaymentMethod.WALLET);
            rideService.dispatch(ride5a);
            clock.advanceTo(ride5a.getExpectedArrivalAt());
            rideService.captainArrives(ride5a);
            clock.advanceMinutes(6);
            Money fee5 = rideService.cancelNoShow(ride5a);
            System.out.println("No-show cancel " + ride5a.getId() + ": deferred fee " + fee5
                    + " -> Total carried forward for Karthik: " + world.karthik().getOutstandingFeesTotal());

            clock.advanceMinutes(10);
            Ride ride5b = rideService.bookRide(world.karthik(), ChennaiPlaces.KOYAMBEDU, ChennaiPlaces.ANNA_NAGAR,
                    VehicleType.BIKE, 1, PaymentMethod.WALLET);
            rideService.dispatch(ride5b);
            clock.advanceTo(ride5b.getExpectedArrivalAt());
            rideService.captainArrives(ride5b);
            rideService.startRide(ride5b, ride5b.revealOtpTo(world.karthik()));
            clock.advanceTo(ride5b.getExpectedDropAt());
            FareReceipt rcp5b = rideService.completeTripAndPay(ride5b);
            System.out.println(rcp5b.formatReceipt());
        } catch (RideHailingException ex) {
            System.out.println("Scenario 5 notice: " + ex.getMessage());
        }

        // 6. Wrong OTP twice then right; plus separate ride with 3 wrong OTPs (auto-cancelled)
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 13, 0));
        System.out.println("\n--- [6] 01:00 PM OTP Verification (2 Wrong -> Right, and 3 Wrong -> Auto-Cancel) ---");
        try {
            Ride ride6a = rideService.bookRide(world.suresh(), ChennaiPlaces.CHENNAI_CENTRAL, ChennaiPlaces.T_NAGAR,
                    VehicleType.AUTO, 2, PaymentMethod.WALLET);
            rideService.dispatch(ride6a);
            clock.advanceTo(ride6a.getExpectedArrivalAt());
            rideService.captainArrives(ride6a);

            for (String badOtp : List.of("0000", "1111")) {
                try {
                    rideService.startRide(ride6a, badOtp);
                } catch (InvalidOtpException ex) {
                    System.out.println("  Caught InvalidOtpException: " + ex.getMessage());
                }
            }
            rideService.startRide(ride6a, ride6a.revealOtpTo(world.suresh()));
            clock.advanceTo(ride6a.getExpectedDropAt());
            FareReceipt rcp6a = rideService.completeTripAndPay(ride6a);
            System.out.println("Ride " + ride6a.getId() + " succeeded after valid OTP | Total: " + rcp6a.getTotal());

            clock.advanceMinutes(5);
            Ride ride6b = rideService.bookRide(world.meenakshi(), ChennaiPlaces.ADYAR, ChennaiPlaces.VELACHERY,
                    VehicleType.AUTO, 1, PaymentMethod.WALLET);
            rideService.dispatch(ride6b);
            clock.advanceTo(ride6b.getExpectedArrivalAt());
            rideService.captainArrives(ride6b);
            for (String badOtp : List.of("9001", "9002", "9003")) {
                try {
                    rideService.startRide(ride6b, badOtp);
                } catch (InvalidOtpException ex) {
                    System.out.println("  Caught InvalidOtpException (" + ride6b.getId() + "): " + ex.getMessage());
                }
            }
            System.out.println("Ride " + ride6b.getId() + " final status: " + ride6b.getStatus()
                    + " (Reason: " + ride6b.getCancellationReason() + ", Fee: " + ride6b.getCancellationFee() + ")");
        } catch (RideHailingException ex) {
            System.out.println("Scenario 6 notice: " + ex.getMessage());
        }

        // 7. Change destination mid-trip AND End early on another ride
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 14, 0));
        System.out.println("\n--- [7] 02:00 PM Mid-Trip Change Destination & End Early ---");
        try {
            // Ride 7a: Divya (at Chromepet) books Cab Premium -> Tambaram, changes destination mid-trip to Chennai Airport
            Ride ride7a = rideService.bookRide(world.divya(), ChennaiPlaces.CHROMEPET, ChennaiPlaces.TAMBARAM,
                    VehicleType.CAB_PREMIUM, 2, PaymentMethod.WALLET);
            rideService.dispatch(ride7a);
            clock.advanceTo(ride7a.getExpectedArrivalAt());
            rideService.captainArrives(ride7a);
            rideService.startRide(ride7a, ride7a.revealOtpTo(world.divya()));
            clock.advanceMinutes(4);
            rideService.changeDestination(ride7a, ChennaiPlaces.CHENNAI_AIRPORT);
            try {
                rideService.changeDestination(ride7a, ChennaiPlaces.GUINDY);
            } catch (RideHailingException ex) {
                System.out.println("  Second changeDestination blocked cleanly: " + ex.getMessage());
            }
            clock.advanceTo(ride7a.getExpectedDropAt());
            FareReceipt rcp7a = rideService.completeTripAndPay(ride7a);
            System.out.println(String.format("Changed-destination ride %s completed: %.2f km, %s",
                    ride7a.getId(), ride7a.actualDistanceKm(), rcp7a.getTotal()));

            // Ride 7b: Suresh (at T. Nagar) books Bike -> Adyar, ends trip early after 5 min
            clock.advanceMinutes(5);
            Ride ride7b = rideService.bookRide(world.suresh(), ChennaiPlaces.T_NAGAR, ChennaiPlaces.ADYAR,
                    VehicleType.BIKE, 1, PaymentMethod.WALLET);
            rideService.dispatch(ride7b);
            clock.advanceTo(ride7b.getExpectedArrivalAt());
            rideService.captainArrives(ride7b);
            rideService.startRide(ride7b, ride7b.revealOtpTo(world.suresh()));
            clock.advanceMinutes(5);
            FareReceipt rcp7b = rideService.endEarly(ride7b);
            System.out.println(String.format("Ended-early ride %s stopped at %s: %.2f km billed, Total: %s",
                    ride7b.getId(), ride7b.getCurrentDrop().getName(), ride7b.actualDistanceKm(), rcp7b.getTotal()));
        } catch (RideHailingException ex) {
            System.out.println("Scenario 7 notice: " + ex.getMessage());
        }

        // 8. UPI failure during 15:00-15:30 bank outage -> PAYMENT_PENDING -> booking refused -> retry with Cash succeeds
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 15, 5));
        System.out.println("\n--- [8] 03:05 PM UPI Bank Outage -> PAYMENT_PENDING -> Refusal -> Cash Retry ---");
        try {
            Location sureshPos = world.suresh().getLocation();
            Ride ride8 = rideService.bookRide(world.suresh(), sureshPos, ChennaiPlaces.GUINDY,
                    VehicleType.AUTO, 1, PaymentMethod.UPI);
            rideService.dispatch(ride8);
            clock.advanceTo(ride8.getExpectedArrivalAt());
            rideService.captainArrives(ride8);
            rideService.startRide(ride8, ride8.revealOtpTo(world.suresh()));
            clock.advanceTo(ride8.getExpectedDropAt());
            rideService.completeTripAndPay(ride8);
            System.out.println("After UPI outage attempt, status = " + ride8.getStatus()
                    + " (Total due: " + ride8.getReceipt().getTotal() + ")");

            try {
                rideService.bookRide(world.suresh(), ChennaiPlaces.GUINDY, ChennaiPlaces.ADYAR, VehicleType.BIKE, 1);
            } catch (RideHailingException ex) {
                System.out.println("  New booking refused cleanly: " + ex.getMessage());
            }

            rideService.retryPayment(ride8, PaymentMethod.CASH);
            System.out.println("After Cash retry, " + ride8.getId() + " status = " + ride8.getStatus());
        } catch (RideHailingException ex) {
            System.out.println("Scenario 8 notice: " + ex.getMessage());
        }

        // 9. Cash dues: Murugan crosses Rs. 500 on cash ride (Adyar -> T. Nagar), then skipped on next cash ride at T. Nagar
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 16, 0));
        System.out.println("\n--- [9] 04:00 PM Cash Dues Threshold (> Rs. 500 Skip) ---");
        try {
            Ride ride9a = rideService.bookRide(world.meenakshi(), ChennaiPlaces.ADYAR, ChennaiPlaces.T_NAGAR,
                    VehicleType.AUTO, 2, PaymentMethod.CASH);
            Captain cap9a = rideService.dispatch(ride9a);
            clock.advanceTo(ride9a.getExpectedArrivalAt());
            rideService.captainArrives(ride9a);
            rideService.startRide(ride9a, ride9a.revealOtpTo(world.meenakshi()));
            clock.advanceTo(ride9a.getExpectedDropAt());
            rideService.completeTripAndPay(ride9a);
            System.out.println(cap9a.getName() + " collected cash -> dues now " + cap9a.getDuesOwed()
                    + " (blockedForCash=" + cap9a.isBlockedForCash() + ")");

            clock.advanceMinutes(5);
            Ride ride9b = rideService.bookRide(world.meenakshi(), ChennaiPlaces.T_NAGAR, ChennaiPlaces.VELACHERY,
                    VehicleType.AUTO, 1, PaymentMethod.CASH);
            Captain cap9b = rideService.dispatch(ride9b);
            System.out.println("Next cash ride assigned to: " + cap9b.getName());
            ride9b.getOfferLog().forEach(o -> System.out.println("  * " + o));
            clock.advanceTo(ride9b.getExpectedArrivalAt());
            rideService.captainArrives(ride9b);
            rideService.startRide(ride9b, ride9b.revealOtpTo(world.meenakshi()));
            clock.advanceTo(ride9b.getExpectedDropAt());
            rideService.completeTripAndPay(ride9b);
        } catch (RideHailingException ex) {
            System.out.println("Scenario 9 notice: " + ex.getMessage());
        }

        // 10. Night ride at 11:30 PM with FIRSTRIDE coupon
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 23, 30));
        System.out.println("\n--- [10] 11:30 PM Night Ride with FIRSTRIDE Coupon: Arun (Tambaram -> Chromepet) ---");
        try {
            Ride ride10 = rideService.bookRide(world.arun(), ChennaiPlaces.TAMBARAM, ChennaiPlaces.CHROMEPET,
                    VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET, "FIRSTRIDE");
            rideService.dispatch(ride10);
            clock.advanceTo(ride10.getExpectedArrivalAt());
            rideService.captainArrives(ride10);
            rideService.startRide(ride10, ride10.revealOtpTo(world.arun()));
            clock.advanceTo(ride10.getExpectedDropAt());
            FareReceipt rcp10 = rideService.completeTripAndPay(ride10);
            System.out.println(rcp10.formatReceipt());
        } catch (RideHailingException ex) {
            System.out.println("Scenario 10 notice: " + ex.getMessage());
        }

        // 11. Ratings for all completed rides, leaderboard, and flagged captains
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 23, 55));
        System.out.println("\n--- [11] 11:55 PM Ratings, Leaderboard & Flagged Captains ---");
        for (Ride r : rideService.getAllRides()) {
            if (r.getStatus() == RideStatus.COMPLETED) {
                int capStars = r.getCaptain().equals(world.muruganAutoFlaggedAndHighDues()) ? 3 : 5;
                try {
                    ratingService.rateBothSides(r, capStars, 5);
                } catch (RideHailingException ex) {
                    System.out.println("Rating notice: " + ex.getMessage());
                }
            }
        }
        System.out.println("Captain Leaderboard:");
        for (Captain c : ratingService.leaderboard(captainService.findAll())) {
            System.out.printf("  %-14s (%s) | Avg: %.2f (%d ratings) | Acceptance: %.0f%%%n",
                    c.getName(), c.getId(), c.getAverageRating(), c.getRatingCount(), c.getAcceptanceRatePercent());
        }
        List<Captain> flagged = ratingService.flaggedCaptains(captainService.findAll());
        System.out.println("Flagged Captains (< 4.0 with >= 5 ratings):");
        flagged.forEach(c -> System.out.printf("  [FLAGGED] %s (%s) avg=%.2f (%d ratings)%n",
                c.getName(), c.getId(), c.getAverageRating(), c.getRatingCount()));

        // Sample notification log snippet
        System.out.println("\nSample Customer Notification Log (WhatsApp/SMS/Push):");
        System.out.print(notificationLog.printForUser(world.arun()));

        // 12. End-of-day earnings report
        clock.advanceTo(LocalDateTime.of(2026, 12, 10, 23, 59));
        System.out.println("\n--- [12] 11:59 PM End-of-Day Report ---");
        System.out.println(earningsService.formatEndOfDayReport(captainService.findAll()));
    }

    private static void runInteractiveMenu() {
        SimulatedClock clock = new SimulatedClock(LocalDateTime.of(2026, 12, 10, 9, 0));
        Random random = new Random(SIMULATION_SEED);
        CustomerService customerService = new CustomerService();
        CaptainService captainService = new CaptainService();
        FareService fareService = new FareService();
        MatchingService matchingService = new MatchingService();
        EarningsService earningsService = new EarningsService();
        PaymentService paymentService = new PaymentService(earningsService, random);
        NotificationLog notificationLog = new NotificationLog();
        List<Notifier> notifiers = List.of(
                new PushNotifier(notificationLog, clock),
                new SmsNotifier(notificationLog, clock),
                new WhatsAppNotifier(notificationLog, clock)
        );
        RideService rideService = new RideService(
                clock, captainService, fareService, matchingService, paymentService, notifiers, random);

        ChennaiWorld.SeededActors world;
        try {
            world = ChennaiWorld.seed(customerService, captainService, clock.now());
        } catch (RideHailingException ex) {
            System.out.println("Initialization failed: " + ex.getMessage());
            return;
        }

        Scanner scanner = new Scanner(System.in);
        boolean running = true;
        while (running) {
            System.out.println("\n=== CHENNAI RIDE APP MENU (" + clock.formattedTime() + ") ===");
            System.out.println("1. Customer App: Fare Estimates (Egmore -> Tambaram)");
            System.out.println("2. Customer App: Book & Dispatch Ride for Arun");
            System.out.println("3. Captain App: List Captains & Settle Dues");
            System.out.println("4. Operations Dashboard: Earnings Report");
            System.out.println("5. Advance Simulated Clock (+15 min)");
            System.out.println("6. Run Self-Check Suite");
            System.out.println("0. Exit");
            System.out.print("Select option: ");

            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "1" -> {
                    try {
                        for (FareEstimate e : rideService.estimateAll(ChennaiPlaces.EGMORE, ChennaiPlaces.TAMBARAM)) {
                            System.out.println("  " + e);
                        }
                    } catch (RideHailingException ex) {
                        System.out.println("Error: " + ex.getMessage());
                    }
                }
                case "2" -> {
                    try {
                        Ride r = rideService.bookRide(world.arun(), world.arun().getLocation(),
                                ChennaiPlaces.T_NAGAR, VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET);
                        Captain c = rideService.dispatch(r);
                        System.out.println("Booked " + r.getId() + " with " + c.getName() + " OTP=" + r.revealOtpTo(world.arun()));
                    } catch (RideHailingException ex) {
                        System.out.println("Booking notice: " + ex.getMessage());
                    }
                }
                case "3" -> {
                    for (Captain c : captainService.findAll()) {
                        System.out.println("  " + c);
                    }
                }
                case "4" -> System.out.println(earningsService.formatEndOfDayReport(captainService.findAll()));
                case "5" -> System.out.println("Clock moved to " + clock.advanceMinutes(15));
                case "6" -> new SelfCheck().runAll();
                case "0" -> running = false;
                default -> System.out.println("Invalid choice.");
            }
        }
    }
}
