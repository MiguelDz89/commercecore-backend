package com.commercecore.diaz.catalog.application;

public class TypedExchangeRateConflictException extends RuntimeException {
    public enum Reason { DAILY_IDENTITY_EXISTS, VERSION_MISMATCH, CONCURRENT_MODIFICATION }

    private final Reason reason;

    public TypedExchangeRateConflictException(Reason reason) {
        super(switch (reason) {
            case DAILY_IDENTITY_EXISTS -> "Daily rate already exists";
            case VERSION_MISMATCH -> "Daily rate version is stale";
            case CONCURRENT_MODIFICATION -> "Daily rate changed during correction";
        });
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
