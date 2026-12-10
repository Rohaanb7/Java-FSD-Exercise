package com.ridehailing.app;

import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.*;
import com.ridehailing.service.CaptainService;
import com.ridehailing.service.CustomerService;

import java.time.LocalDateTime;

public final class ChennaiWorld {

    public record SeededActors(
            Customer arun,
            Customer divya,
            Customer karthik,
            Customer meenakshi,
            Customer suresh,
            Captain vigneshBike,
            Captain prakashBike,
            Captain muruganAutoFlaggedAndHighDues,
            Captain selvamAuto,
            Captain rameshCabEcoShortTrips,
            Captain senthilCabEco,
            Captain deepakCabEco,
            Captain ganesanCabEcoKycPending,
            Captain balajiCabPrem,
            Captain aravindCabPrem
    ) {}

    private ChennaiWorld() {
    }

    public static SeededActors seed(CustomerService customerService,
                                    CaptainService captainService,
                                    LocalDateTime startTime) throws CaptainNotEligibleException {
        Customer arun = customerService.register(new Customer(
                "Arun Kumar", "+91 98401 11001", ChennaiPlaces.EGMORE, "arun@okhdfcbank", Money.of(1500)));
        Customer divya = customerService.register(new Customer(
                "Divya Sundaram", "+91 98401 11002", ChennaiPlaces.EGMORE, "divya@okicici", Money.of(1000)));
        Customer karthik = customerService.register(new Customer(
                "Karthik Raja", "+91 98401 11003", ChennaiPlaces.KOYAMBEDU, "karthik@oksbi", Money.of(800)));
        Customer meenakshi = customerService.register(new Customer(
                "Meenakshi Raman", "+91 98401 11004", ChennaiPlaces.ADYAR, "meenakshi@okaxis", Money.of(900)));
        Customer suresh = customerService.register(new Customer(
                "Suresh Babu", "+91 98401 11005", ChennaiPlaces.CHENNAI_CENTRAL, "suresh@ybl", Money.of(600)));

        Captain vigneshBike = captainService.register(new Captain(
                "Vignesh R.", "+91 98402 22001", ChennaiPlaces.CHENNAI_CENTRAL,
                new Bike("TN-09-AB-1101", "Hero Splendor", "Black")));
        vigneshBike.verifyKyc();
        vigneshBike.goOnline(ChennaiPlaces.CHENNAI_CENTRAL, startTime);

        Captain prakashBike = captainService.register(new Captain(
                "Prakash K.", "+91 98402 22002", ChennaiPlaces.KOYAMBEDU,
                new Bike("TN-01-CD-2202", "Honda Activa", "Blue")));
        prakashBike.verifyKyc();
        prakashBike.goOnline(ChennaiPlaces.KOYAMBEDU, startTime);

        // Existing captain with 5 ratings summing to 19 (avg 3.80 -> flagged) and Rs. 465 opening cash dues
        Captain muruganAuto = captainService.register(new Captain(
                "Murugan S.", "+91 98402 22003", ChennaiPlaces.ADYAR,
                new Auto("TN-09-EF-3301", "Bajaj RE", "Yellow"),
                60.0, 5, 19, Money.of(465), true));
        muruganAuto.goOnline(ChennaiPlaces.ADYAR, startTime);

        Captain selvamAuto = captainService.register(new Captain(
                "Selvam M.", "+91 98402 22004", ChennaiPlaces.CHENNAI_CENTRAL,
                new Auto("TN-10-GH-4402", "Piaggio Ape", "Yellow")));
        selvamAuto.verifyKyc();
        selvamAuto.goOnline(ChennaiPlaces.CHENNAI_CENTRAL, startTime);

        // Short-trip only Cab Economy captain (rejects trips longer than 12 km)
        Captain rameshCabEco = captainService.register(new Captain(
                "Ramesh V.", "+91 98402 22005", ChennaiPlaces.EGMORE,
                new CabEconomy("TN-09-JK-5501", "Maruti Dzire"), 12.0));
        rameshCabEco.verifyKyc();
        rameshCabEco.goOnline(ChennaiPlaces.EGMORE, startTime);

        Captain senthilCabEco = captainService.register(new Captain(
                "Senthil N.", "+91 98402 22006", ChennaiPlaces.T_NAGAR,
                new CabEconomy("TN-07-LM-6602", "Hyundai Aura", "Silver")));
        senthilCabEco.verifyKyc();
        senthilCabEco.goOnline(ChennaiPlaces.T_NAGAR, startTime);

        Captain deepakCabEco = captainService.register(new Captain(
                "Deepak R.", "+91 98402 22007", ChennaiPlaces.KOYAMBEDU,
                new CabEconomy("TN-04-XY-6604", "Honda Amaze")));
        deepakCabEco.verifyKyc();
        deepakCabEco.goOnline(ChennaiPlaces.KOYAMBEDU, startTime);

        // Leaves KYC pending intentionally
        Captain ganesanKycPending = captainService.register(new Captain(
                "Ganesan P.", "+91 98402 22008", ChennaiPlaces.GUINDY,
                new CabEconomy("TN-11-PQ-7703", "Tata Tigor")));

        Captain balajiCabPrem = captainService.register(new Captain(
                "Balaji T.", "+91 98402 22009", ChennaiPlaces.KOYAMBEDU,
                new CabPremium("TN-09-RS-8801", "Toyota Innova Crysta", "Pearl White")));
        balajiCabPrem.verifyKyc();
        balajiCabPrem.goOnline(ChennaiPlaces.KOYAMBEDU, startTime);

        Captain aravindCabPrem = captainService.register(new Captain(
                "Aravind D.", "+91 98402 22010", ChennaiPlaces.CHROMEPET,
                new CabPremium("TN-02-UV-9902", "Kia Carens", "Grey")));
        aravindCabPrem.verifyKyc();
        aravindCabPrem.goOnline(ChennaiPlaces.CHROMEPET, startTime);

        return new SeededActors(
                arun, divya, karthik, meenakshi, suresh,
                vigneshBike, prakashBike, muruganAuto, selvamAuto,
                rameshCabEco, senthilCabEco, deepakCabEco, ganesanKycPending,
                balajiCabPrem, aravindCabPrem
        );
    }
}
