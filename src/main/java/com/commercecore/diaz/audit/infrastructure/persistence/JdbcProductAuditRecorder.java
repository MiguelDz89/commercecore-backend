package com.commercecore.diaz.audit.infrastructure.persistence;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import com.commercecore.diaz.audit.application.AuditOrigin;
import com.commercecore.diaz.audit.application.ProductAuditEvent;
import com.commercecore.diaz.audit.application.ProductAuditRecorder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class JdbcProductAuditRecorder implements ProductAuditRecorder {
    private final AuditEventWriter writer;
    private final ObjectMapper mapper;

    public JdbcProductAuditRecorder(AuditEventWriter writer, ObjectMapper mapper) {
        this.writer = writer;
        this.mapper = mapper;
    }

    @Override
    public void record(ProductAuditEvent event) {
        String permission = event.action() == ProductAuditEvent.Action.CREATED ? "PRODUCT_CREATE" : "PRODUCT_UPDATE";
        writer.write(event(event.tenantId(), event.actorAccountId(), event.productId(),
                "PRODUCT_" + event.action().name(), permission, event.before(), mapper.valueToTree(event.after()), null));
    }

    @Override
    public void recordStatusChanges(UUID tenant, UUID actor, UUID correlationId, String reason,
                                    List<ProductAuditEvent.StatusChange> changes) {
        writer.writeAll(changes.stream().map(change -> event(tenant, actor, change.productId(),
                "PRODUCT_STATUS_CHANGED", "PRODUCT_STATUS_UPDATE", change.before(),
                withReason(change.after(), reason), correlationId)).toList());
    }

    @Override
    public void recordPublicationChange(UUID tenant, UUID actor, UUID correlationId, String reason,
                                        ProductAuditEvent.PublicationChange change) {
        String permission = switch (change.action()) {
            case PUBLISHED -> "PRODUCT_PUBLISH";
            case UNPUBLISHED -> "PRODUCT_UNPUBLISH";
            case REPUBLISHED -> "PRODUCT_REPUBLISH";
        };
        writer.write(event(tenant, actor, change.productId(), "PRODUCT_" + change.action().name(),
                permission, change.before(), withReason(change.after(), reason), correlationId));
    }

    private ObjectNode withReason(ProductAuditEvent.StatusSnapshot snapshot, String reason) {
        ObjectNode after = mapper.valueToTree(snapshot);
        if (reason != null && !reason.isBlank()) after.put("reason", reason);
        return after;
    }

    private AuditEventWriter.Event event(UUID tenant, UUID actor, UUID productId, String action, String permission,
                                         Object before, JsonNode after, UUID correlationId) {
        return new AuditEventWriter.Event(tenant, actor, AuditOrigin.tenant(AuditOrigin.Module.CATALOG, permission),
                "PRODUCT", productId, action, before == null ? null : mapper.valueToTree(before), after, correlationId);
    }
}
