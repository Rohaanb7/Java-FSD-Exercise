package com.ridehailing.service;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.*;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Customer;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.RideEvent;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.Random;

public class PaymentService {
    private final EarningsService earningsService;
    private final Random random;
    private LocalTime upiOutageStart = LocalTime.of(15, 0);
    private LocalTime upiOutageEnd = LocalTime.of(15, 30);

    public PaymentService(EarningsService earningsService, Random random) {
        this.earningsService = Objects.requireNonNull(earningsService, "EarningsService cannot be null");
        this.random = Objects.requireNonNull(random, "Random cannot be null");
    }

    public void setUpiOutageWindow(LocalTime start, LocalTime end) {
        this.upiOutageStart = Objects.requireNonNull(start);
        this.upiOutageEnd = Objects.requireNonNull(end);
    }

    public boolean isUpiInOutage(LocalDateTime time) {
        Objects.requireNonNull(time, "Time cannot be null");
        LocalTime t = time.toLocalTime();
        return !t.isBefore(upiOutageStart) && t.isBefore(upiOutageEnd);
    }

    public Payable createPayable(Customer customer, PaymentMethod method, LocalDateTime time) {
        return switch (method) {
            case UPI -> new UpiPayment(customer.getUpiId(), isUpiInOutage(time), random);
            case CASH -> new CashPayment();
            case WALLET -> new WalletPayment(customer);
        };
    }

    /**
     * Processes payment using dynamic dispatch on Payable (never uses instanceof).
     */
    public PaymentStatus processPayment(Ride ride, Payable payable, LocalDateTime at, List<Notifier> notifiers)
            throws RideHailingException {
        Objects.requireNonNull(ride, "Ride cannot be null");
        Objects.requireNonNull(payable, "Payable cannot be null");
        Objects.requireNonNull(at, "Payment time cannot be null");

        if (ride.getStatus() != RideStatus.IN_PROGRESS && ride.getStatus() != RideStatus.PAYMENT_PENDING) {
            throw new InvalidRideStatusException("Ride " + ride.getId() + " cannot be paid in status " + ride.getStatus());
        }
        if (ride.getReceipt() == null) {
            throw new InvalidRideStatusException("Ride " + ride.getId() + " has no receipt generated yet");
        }

        Money total = ride.getReceipt().getTotal();
        Customer customer = ride.getRequest().getCustomer();

        try {
            PaymentStatus status = payable.pay(total);
            if (status == PaymentStatus.SUCCESS) {
                ride.complete(payable.method(), at);
                earningsService.recordPayment(ride, payable.method(), at);
                dispatchNotification(notifiers, customer, RideEvent.PAYMENT_SUCCESS,
                        ride.getId() + ": " + payable.resultMessage());
                dispatchNotification(notifiers, ride.getCaptain(), RideEvent.PAYMENT_SUCCESS,
                        ride.getId() + ": Payment of " + total + " received via " + payable.method().getLabel());
                dispatchNotification(notifiers, customer, RideEvent.RIDE_COMPLETED,
                        ride.getId() + " completed. Total paid: " + total);
                dispatchNotification(notifiers, ride.getCaptain(), RideEvent.RIDE_COMPLETED,
                        ride.getId() + " completed at " + ride.getCurrentDrop().getName());
                return PaymentStatus.SUCCESS;
            }

            ride.markPaymentPending(at, payable.resultMessage());
            dispatchNotification(notifiers, customer, RideEvent.PAYMENT_FAILED,
                    ride.getId() + ": " + payable.resultMessage());
            return PaymentStatus.FAILED;
        } catch (InsufficientWalletBalanceException ex) {
            ride.markPaymentPending(at, ex.getMessage());
            dispatchNotification(notifiers, customer, RideEvent.PAYMENT_FAILED,
                    ride.getId() + ": " + ex.getMessage());
            throw ex;
        }
    }

    private void dispatchNotification(List<Notifier> notifiers, com.ridehailing.model.user.User recipient,
                                      RideEvent event, String message) {
        if (notifiers == null || recipient == null) return;
        for (Notifier notifier : notifiers) {
            if (notifier.handles(event)) {
                notifier.notify(recipient, event, message);
            }
        }
    }
}
