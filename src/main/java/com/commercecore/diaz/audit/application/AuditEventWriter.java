package com.commercecore.diaz.audit.application;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Records a successful domain mutation in the caller's transaction. */
public interface AuditEventWriter {
    void write(Event event);
    void writeAll(List<Event> events);

    record Event(UUID tenantId, UUID actorId, AuditOrigin origin, String entityType, UUID entityId,
                 String action, JsonNode before, JsonNode after, UUID correlationId) {
        public Event {
            Objects.requireNonNull(origin, "Audit origin");
            Objects.requireNonNull(entityId, "Audited entity");
            requireCode(entityType);
            requireCode(action);
            boolean system = origin.authority() == AuditOrigin.Authority.SYSTEM;
            if (system != (actorId == null)) throw new IllegalArgumentException("Invalid audit actor");
            if (tenantId == null && (origin.authority() == AuditOrigin.Authority.TENANT_PERMISSION
                    || origin.authority() == AuditOrigin.Authority.OWN_MEMBERSHIP)) {
                throw new IllegalArgumentException("Audit authority requires a tenant");
            }
            if ((before != null && !before.isObject()) || (after != null && !after.isObject())) {
                throw new IllegalArgumentException("Invalid audit snapshot");
            }
        }

        private static void requireCode(String value) {
            if (value == null || !value.matches("[A-Z][A-Z0-9_]{0,99}")) {
                throw new IllegalArgumentException("Invalid audit code");
            }
        }
    }
}
