package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;

import java.util.Objects;
import java.util.Random;

public final class UpiPayment implements Payable {
    private final String upiId;
    private final boolean bankInOutage;
    private final Random random;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Payment not attempted";

    public UpiPayment(String upiId, boolean bankInOutage, Random random) {
        if (upiId == null || !upiId.contains("@")) {
            throw new IllegalArgumentException("Invalid UPI ID: " + upiId);
        }
        this.upiId = upiId.trim();
        this.bankInOutage = bankInOutage;
        this.random = Objects.requireNonNull(random, "Random instance cannot be null");
    }

    @Override
    public PaymentStatus pay(Money amount) {
        Objects.requireNonNull(amount, "Payment amount cannot be null");
        if (status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("This UpiPayment instance has already been used");
        }
        if (bankInOutage) {
            status = PaymentStatus.FAILED;
            resultMessage = "UPI payment failed: bank gateway is currently in an outage window for " + upiId;
            return status;
        }
        StringBuilder ref = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            ref.append(random.nextInt(10));
        }
        status = PaymentStatus.SUCCESS;
        resultMessage = "UPI payment succeeded (" + upiId + ", Ref: " + ref + ")";
        return status;
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.UPI;
    }

    @Override
    public PaymentStatus status() {
        return status;
    }

    @Override
    public String resultMessage() {
        return resultMessage;
    }
}
