package com.commercecore.diaz.audit.infrastructure.persistence;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import com.commercecore.diaz.audit.application.AuditOrigin;
import com.commercecore.diaz.audit.application.CatalogSettingsAuditRecorder;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.UUID;

@ApplicationScoped
public class JdbcCatalogSettingsAuditRecorder implements CatalogSettingsAuditRecorder {
    private final AuditEventWriter writer;
    private final ObjectMapper mapper;

    public JdbcCatalogSettingsAuditRecorder(AuditEventWriter writer, ObjectMapper mapper) {
        this.writer = writer;
        this.mapper = mapper;
    }

    @Override
    public void recordUpdate(UUID tenantId, UUID actorAccountId, UUID correlationId, String reason,
                             Snapshot before, Snapshot after) {
        ObjectNode afterData = mapper.valueToTree(after);
        afterData.put("reason", reason);
        writer.write(new AuditEventWriter.Event(tenantId, actorAccountId,
                AuditOrigin.tenant(AuditOrigin.Module.CATALOG, "CATALOG_SETTINGS_UPDATE"),
                "CATALOG_SETTINGS", tenantId, "CATALOG_SETTINGS_UPDATED",
                mapper.valueToTree(before), afterData, correlationId));
    }
}
