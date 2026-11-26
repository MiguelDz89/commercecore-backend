package com.commercecore.diaz.catalog.application;

public final class ProductBatchLimitExceededException extends RuntimeException {
    private final int maxAllowed;
    private final int requestedCount;

    public ProductBatchLimitExceededException(int maxAllowed, int requestedCount) {
        super("The product batch exceeds its limit");
        this.maxAllowed = maxAllowed;
        this.requestedCount = requestedCount;
    }

    public int maxAllowed() {
        return maxAllowed;
    }

    public int requestedCount() {
        return requestedCount;
    }
}
