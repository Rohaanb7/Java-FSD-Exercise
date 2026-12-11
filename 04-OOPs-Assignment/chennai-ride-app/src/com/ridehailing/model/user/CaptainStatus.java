package com.ridehailing.model.user;

public enum CaptainStatus {
    KYC_PENDING,
    OFFLINE,
    AVAILABLE,
    ON_RIDE;

    public boolean canReceiveOffers() {
        return this == AVAILABLE;
    }
}
