package com.commercecore.diaz.audit.infrastructure.persistence;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import com.commercecore.diaz.audit.application.TenantAuditEvent;
import com.commercecore.diaz.audit.application.TenantAuditRecorder;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Map;

@ApplicationScoped
public class JdbcTenantAuditRecorder implements TenantAuditRecorder {
    private final AuditEventWriter writer;
    private final ObjectMapper mapper;

    public JdbcTenantAuditRecorder(AuditEventWriter writer, ObjectMapper mapper) {
        this.writer = writer;
        this.mapper = mapper;
    }

    @Override
    public void record(TenantAuditEvent event) {
        var before = event.previousPermissions() == null ? null
                : mapper.valueToTree(Map.of("permissions", event.previousPermissions().stream().sorted().toList()));
        var after = event.newPermissions() != null
                ? mapper.valueToTree(Map.of("permissions", event.newPermissions().stream().sorted().toList()))
                : event.relatedEntityId() == null ? null : mapper.valueToTree(Map.of("relatedEntityId", event.relatedEntityId()));
        writer.write(new AuditEventWriter.Event(event.tenantId(), event.actorUserId(), event.origin(),
                event.entityType().name(), event.entityId(), event.action().name(), before, after, event.correlationId()));
    }
}
