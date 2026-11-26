package com.commercecore.diaz.audit.application;

import java.util.Locale;
import java.util.Objects;

/** Authority actually checked by the case of use, separate from the scope of its resource. */
public record AuditOrigin(Module module, Authority authority, String permission) {
    public enum Module {
        CATALOG, IDENTITY, ONBOARDING, TENANT, PLATFORM;

        public String code() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Authority { TENANT_PERMISSION, PLATFORM, OWN_MEMBERSHIP, SYSTEM }

    public AuditOrigin {
        Objects.requireNonNull(module, "Audit module");
        Objects.requireNonNull(authority, "Audit authority");
        boolean valid = switch (authority) {
            case TENANT_PERMISSION -> permission != null && permission.matches("[A-Z][A-Z0-9_]{0,99}");
            case PLATFORM -> "PLATFORM_SUPER_ADMIN".equals(permission);
            case OWN_MEMBERSHIP, SYSTEM -> permission == null;
        };
        if (!valid) throw new IllegalArgumentException("Invalid audit authority context");
    }

    public static AuditOrigin tenant(Module module, String permission) {
        return new AuditOrigin(module, Authority.TENANT_PERMISSION, permission);
    }

    public static AuditOrigin platform(Module module) {
        return new AuditOrigin(module, Authority.PLATFORM, "PLATFORM_SUPER_ADMIN");
    }

    public static AuditOrigin ownMembership() {
        return new AuditOrigin(Module.IDENTITY, Authority.OWN_MEMBERSHIP, null);
    }

    public static AuditOrigin system(Module module) {
        return new AuditOrigin(module, Authority.SYSTEM, null);
    }
}
