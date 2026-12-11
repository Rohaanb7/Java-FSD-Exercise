package com.ridehailing.service;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

public class EarningsService {
    public static final int COMMISSION_PERCENT = 20;

    public static final class DayEarnings {
        private final LocalDate date;
        private final String captainId;
        private final String captainName;
        private int ridesCompleted;
        private Money rideEarnings = Money.ZERO;
        private Money feeEarnings = Money.ZERO;
        private Money platformCommission = Money.ZERO;
        private Money gstCollected = Money.ZERO;
        private Money cashCollected = Money.ZERO;
        private Money digitalCollected = Money.ZERO;

        public DayEarnings(LocalDate date, String captainId, String captainName) {
            this.date = Objects.requireNonNull(date);
            this.captainId = Objects.requireNonNull(captainId);
            this.captainName = Objects.requireNonNull(captainName);
        }

        public LocalDate getDate() { return date; }
        public String getCaptainId() { return captainId; }
        public String getCaptainName() { return captainName; }
        public int getRidesCompleted() { return ridesCompleted; }
        public Money getRideEarnings() { return rideEarnings; }
        public Money getFeeEarnings() { return feeEarnings; }
        public Money getTotalCaptainEarnings() { return rideEarnings.plus(feeEarnings); }
        public Money getPlatformCommission() { return platformCommission; }
        public Money getGstCollected() { return gstCollected; }
        public Money getCashCollected() { return cashCollected; }
        public Money getDigitalCollected() { return digitalCollected; }

        @Override
        public String toString() {
            return String.format("%-14s (%s) | Rides: %d | Ride Earn: %-9s | Fee Earn: %-8s | Total Earn: %-9s | Cash: %-9s | Digital: %-9s",
                    captainName, captainId, ridesCompleted, rideEarnings, feeEarnings,
                    getTotalCaptainEarnings(), cashCollected, digitalCollected);
        }
    }

    private final Map<String, DayEarnings> perCaptainDay = new LinkedHashMap<>();
    private Money totalPaidByCustomers = Money.ZERO;
    private Money totalCaptainEarnings = Money.ZERO;
    private Money totalCommission = Money.ZERO;
    private Money totalGst = Money.ZERO;
    private Money totalCashCollected = Money.ZERO;
    private Money totalDigitalCollected = Money.ZERO;

    public void recordPayment(Ride ride, PaymentMethod method, LocalDateTime paidAt) {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(method, "Payment method cannot be null");
        Objects.requireNonNull(paidAt, "Payment time cannot be null");

        FareReceipt receipt = Objects.requireNonNull(ride.getReceipt(), "Receipt required to record earnings");
        Captain rideCaptain = Objects.requireNonNull(ride.getCaptain(), "Captain required to record earnings");
        LocalDate day = paidAt.toLocalDate();

        DayEarnings rideCaptainRecord = getOrCreate(day, rideCaptain);

        Money netRideFare = receipt.getNetRideFare();
        Money rideCommission = netRideFare.percent(COMMISSION_PERCENT);
        Money rideCaptainShare = netRideFare.minus(rideCommission);

        rideCaptainRecord.ridesCompleted++;
        rideCaptainRecord.rideEarnings = rideCaptainRecord.rideEarnings.plus(rideCaptainShare);
        rideCaptainRecord.platformCommission = rideCaptainRecord.platformCommission.plus(rideCommission);
        rideCaptainRecord.gstCollected = rideCaptainRecord.gstCollected.plus(receipt.getGst());

        Money paidTotal = receipt.getTotal();
        if (method == PaymentMethod.CASH) {
            rideCaptainRecord.cashCollected = rideCaptainRecord.cashCollected.plus(paidTotal);
            Money duesToAdd = paidTotal.minus(rideCaptainShare);
            rideCaptain.addDues(duesToAdd);
            totalCashCollected = totalCashCollected.plus(paidTotal);
        } else {
            rideCaptainRecord.digitalCollected = rideCaptainRecord.digitalCollected.plus(paidTotal);
            totalDigitalCollected = totalDigitalCollected.plus(paidTotal);
        }

        Money totalFeesCommission = Money.ZERO;
        Money totalFeesCaptainShare = Money.ZERO;
        for (OutstandingFee fee : receipt.getPreviousFeeDetails()) {
            Money feeCommission = fee.getAmount().percent(COMMISSION_PERCENT);
            Money feeCaptainShare = fee.getAmount().minus(feeCommission);
            totalFeesCommission = totalFeesCommission.plus(feeCommission);
            totalFeesCaptainShare = totalFeesCaptainShare.plus(feeCaptainShare);

            Captain lostCaptain = fee.getOwedToCaptain();
            if (lostCaptain != null) {
                DayEarnings lostRecord = getOrCreate(day, lostCaptain);
                lostRecord.feeEarnings = lostRecord.feeEarnings.plus(feeCaptainShare);
                lostRecord.platformCommission = lostRecord.platformCommission.plus(feeCommission);
            }
        }

        totalPaidByCustomers = totalPaidByCustomers.plus(paidTotal);
        totalCaptainEarnings = totalCaptainEarnings.plus(rideCaptainShare).plus(totalFeesCaptainShare);
        totalCommission = totalCommission.plus(rideCommission).plus(totalFeesCommission);
        totalGst = totalGst.plus(receipt.getGst());
    }

    private DayEarnings getOrCreate(LocalDate day, Captain captain) {
        String key = day + "|" + captain.getId();
        return perCaptainDay.computeIfAbsent(key, k -> new DayEarnings(day, captain.getId(), captain.getName()));
    }

    public boolean isBalanced() {
        Money allocationSum = totalCaptainEarnings.plus(totalCommission).plus(totalGst);
        Money channelSum = totalCashCollected.plus(totalDigitalCollected);
        return totalPaidByCustomers.equals(allocationSum) && totalPaidByCustomers.equals(channelSum);
    }

    public List<DayEarnings> getAllDayEarnings() {
        return new ArrayList<>(perCaptainDay.values());
    }

    public Money getTotalPaidByCustomers() { return totalPaidByCustomers; }
    public Money getTotalCaptainEarnings() { return totalCaptainEarnings; }
    public Money getTotalCommission() { return totalCommission; }
    public Money getTotalGst() { return totalGst; }
    public Money getTotalCashCollected() { return totalCashCollected; }
    public Money getTotalDigitalCollected() { return totalDigitalCollected; }

    public String formatEndOfDayReport(List<Captain> captains) {
        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\n");
        sb.append("                          END-OF-DAY EARNINGS REPORT                            \n");
        sb.append("================================================================================\n");
        for (DayEarnings de : perCaptainDay.values()) {
            sb.append("  ").append(de).append('\n');
        }
        sb.append("--------------------------------------------------------------------------------\n");
        sb.append("Captain Dues Balances:\n");
        for (Captain c : captains) {
            if (!c.getDuesOwed().isZero()) {
                sb.append(String.format("  %-14s (%s): Dues Owed = %s %s%n",
                        c.getName(), c.getId(), c.getDuesOwed(),
                        c.isBlockedForCash() ? "[BLOCKED FOR CASH]" : ""));
            }
        }
        sb.append("--------------------------------------------------------------------------------\n");
        sb.append(String.format("  Total Paid by Customers : %s%n", totalPaidByCustomers));
        sb.append(String.format("  Total Captain Earnings  : %s%n", totalCaptainEarnings));
        sb.append(String.format("  Total Platform Comm.    : %s%n", totalCommission));
        sb.append(String.format("  Total GST (5%%)          : %s%n", totalGst));
        sb.append(String.format("  Cash / Digital Split    : %s cash + %s digital%n",
                totalCashCollected, totalDigitalCollected));
        sb.append(String.format("  Books balanced          : %s%n", isBalanced() ? "YES" : "NO"));
        sb.append("================================================================================");
        return sb.toString();
    }
}
