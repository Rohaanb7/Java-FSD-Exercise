package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;

import java.util.Objects;

public final class CashPayment implements Payable {
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Cash payment not attempted";

    @Override
    public PaymentStatus pay(Money amount) {
        Objects.requireNonNull(amount, "Payment amount cannot be null");
        if (status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("This CashPayment instance has already been used");
        }
        status = PaymentStatus.SUCCESS;
        resultMessage = "Cash collected by captain: " + amount;
        return status;
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.CASH;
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
