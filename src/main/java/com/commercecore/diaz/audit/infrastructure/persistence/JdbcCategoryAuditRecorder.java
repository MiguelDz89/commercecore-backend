package com.commercecore.diaz.audit.infrastructure.persistence;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import com.commercecore.diaz.audit.application.AuditOrigin;
import com.commercecore.diaz.audit.application.CategoryAuditEvent;
import com.commercecore.diaz.audit.application.CategoryAuditRecorder;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class JdbcCategoryAuditRecorder implements CategoryAuditRecorder {
    private final AuditEventWriter writer;
    private final ObjectMapper mapper;

    public JdbcCategoryAuditRecorder(AuditEventWriter writer, ObjectMapper mapper) {
        this.writer = writer;
        this.mapper = mapper;
    }

    @Override
    public void record(CategoryAuditEvent event) {
        writer.write(new AuditEventWriter.Event(event.tenantId(), event.actorAccountId(),
                AuditOrigin.tenant(AuditOrigin.Module.CATALOG, event.action().permission()),
                "CATEGORY", event.categoryId(), "CATEGORY_" + event.action().name(),
                event.before() == null ? null : mapper.valueToTree(event.before()), mapper.valueToTree(event.after()), null));
    }
}
