package com.ridehailing.model.payment;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Customer;

import java.util.Objects;

public final class WalletPayment implements Payable {
    private final Customer customer;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Wallet payment not attempted";

    public WalletPayment(Customer customer) {
        this.customer = Objects.requireNonNull(customer, "Customer cannot be null");
    }

    @Override
    public PaymentStatus pay(Money amount) throws InsufficientWalletBalanceException {
        Objects.requireNonNull(amount, "Payment amount cannot be null");
        if (status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("This WalletPayment instance has already been used");
        }
        try {
            customer.debitWallet(amount);
            status = PaymentStatus.SUCCESS;
            resultMessage = "Paid " + amount + " from wallet (remaining balance: " + customer.getWalletBalance() + ")";
            return status;
        } catch (InsufficientWalletBalanceException ex) {
            status = PaymentStatus.FAILED;
            resultMessage = ex.getMessage();
            throw ex;
        }
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.WALLET;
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
