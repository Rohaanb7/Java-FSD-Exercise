package com.ridehailing.model.user;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;

import java.util.*;

public class Customer extends User {
    private static int nextCustomerSeq = 1001;
    private static final Money MAX_TOPUP = Money.of(10_000);

    private final String upiId;
    private Money walletBalance;
    private final List<Ride> rideHistory = new ArrayList<>();
    private final List<OutstandingFee> outstandingFees = new ArrayList<>();
    private final Set<String> usedCoupons = new HashSet<>();

    public Customer(String name, String phone, Location location, String upiId) {
        this(name, phone, location, upiId, Money.ZERO);
    }

    public Customer(String name, String phone, Location location, String upiId, Money initialWalletBalance) {
        super("CUS-" + (nextCustomerSeq++), name, phone, location);
        if (upiId == null || !upiId.contains("@")) {
            throw new IllegalArgumentException("UPI ID must contain '@': " + upiId);
        }
        this.upiId = upiId.trim();
        this.walletBalance = Objects.requireNonNull(initialWalletBalance, "Initial wallet balance cannot be null");
    }

    @Override
    public String getRole() {
        return "Customer";
    }

    public String getUpiId() {
        return upiId;
    }

    public Money getWalletBalance() {
        return walletBalance;
    }

    public void updateLocation(Location location) {
        moveTo(location);
    }

    public void topUpWallet(Money amount) {
        Objects.requireNonNull(amount, "Top-up amount cannot be null");
        if (!amount.isGreaterThan(Money.ZERO)) {
            throw new IllegalArgumentException("Top-up amount must be positive: " + amount);
        }
        if (amount.isGreaterThan(MAX_TOPUP)) {
            throw new IllegalArgumentException("Single top-up cannot exceed " + MAX_TOPUP + ": " + amount);
        }
        this.walletBalance = this.walletBalance.plus(amount);
    }

    public void debitWallet(Money amount) throws InsufficientWalletBalanceException {
        Objects.requireNonNull(amount, "Debit amount cannot be null");
        if (this.walletBalance.isLessThan(amount)) {
            throw new InsufficientWalletBalanceException(
                    "Insufficient wallet balance: available " + walletBalance + ", required " + amount,
                    walletBalance,
                    amount
            );
        }
        this.walletBalance = this.walletBalance.minus(amount);
    }

    public void addRideToHistory(Ride ride) {
        Objects.requireNonNull(ride, "Ride cannot be null");
        this.rideHistory.add(ride);
    }

    public List<Ride> getRideHistory() {
        return Collections.unmodifiableList(rideHistory);
    }

    public void addOutstandingFee(OutstandingFee fee) {
        Objects.requireNonNull(fee, "Outstanding fee cannot be null");
        this.outstandingFees.add(fee);
    }

    public List<OutstandingFee> getOutstandingFees() {
        return Collections.unmodifiableList(outstandingFees);
    }

    public Money getOutstandingFeesTotal() {
        Money sum = Money.ZERO;
        for (OutstandingFee fee : outstandingFees) {
            sum = sum.plus(fee.getAmount());
        }
        return sum;
    }

    public List<OutstandingFee> consumeOutstandingFees() {
        List<OutstandingFee> cleared = List.copyOf(outstandingFees);
        outstandingFees.clear();
        return cleared;
    }

    public boolean hasUsedCoupon(String couponCode) {
        if (couponCode == null) return false;
        return usedCoupons.contains(couponCode.trim().toUpperCase(Locale.ROOT));
    }

    public void markCouponUsed(String couponCode) {
        if (couponCode != null && !couponCode.isBlank()) {
            usedCoupons.add(couponCode.trim().toUpperCase(Locale.ROOT));
        }
    }
}
