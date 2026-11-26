package com.commercecore.diaz.catalog.application;

public class CatalogSettingsConflictException extends RuntimeException {
    public CatalogSettingsConflictException(String message) {
        super(message);
    }

    public CatalogSettingsConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
