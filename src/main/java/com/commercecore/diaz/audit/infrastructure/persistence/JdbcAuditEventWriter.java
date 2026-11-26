package com.commercecore.diaz.audit.infrastructure.persistence;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import com.commercecore.diaz.audit.infrastructure.http.AuditRequestPeer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.arc.Arc;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.TransactionSynchronizationRegistry;
import jakarta.transaction.Transactional;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

@ApplicationScoped
public class JdbcAuditEventWriter implements AuditEventWriter {
    private static final Object CORRELATION_KEY = new Object();
    private static final String INSERT = """
            INSERT INTO audit_event(audit_id, tenant_id, actor_user_id, entity_type, entity_id, action,
                    before_data, after_data, correlation_id, occurred_at, actor_context, source_ip, source_module, outcome)
            VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?, ?, CAST(? AS jsonb),
                    CAST(? AS inet), ?, 'SUCCESS')
            """;

    private final DataSource source;
    private final ObjectMapper mapper;
    private final TransactionSynchronizationRegistry transactions;
    private final AuditRequestPeer peer;

    public JdbcAuditEventWriter(DataSource source, ObjectMapper mapper,
                                TransactionSynchronizationRegistry transactions, AuditRequestPeer peer) {
        this.source = source;
        this.mapper = mapper;
        this.transactions = transactions;
        this.peer = peer;
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void write(Event event) {
        writeAll(List.of(event));
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void writeAll(List<Event> events) {
        if (events.isEmpty()) return;
        String address = Arc.container().requestContext().isActive() ? peer.address() : null;
        try (var connection = source.getConnection(); var statement = connection.prepareStatement(INSERT)) {
            for (Event event : events) {
                bind(statement, event, address);
                if (statement.executeUpdate() != 1) throw new IllegalStateException("Audit event was not inserted");
            }
        } catch (SQLException | JsonProcessingException error) {
            throw new IllegalStateException("Unable to persist audit event", error);
        }
    }

    private void bind(PreparedStatement statement, Event event, String address)
            throws SQLException, JsonProcessingException {
        var context = mapper.createObjectNode();
        context.put("schemaVersion", 1);
        context.put("actorKind", event.actorId() == null ? "SYSTEM" : "HUMAN");
        context.put("scope", event.tenantId() == null ? "GLOBAL" : "TENANT");
        context.put("authority", event.origin().authority().name());
        if (event.origin().permission() != null) context.put("permission", event.origin().permission());

        statement.setObject(1, UUID.randomUUID());
        statement.setObject(2, event.tenantId());
        statement.setObject(3, event.actorId());
        statement.setString(4, event.entityType());
        statement.setObject(5, event.entityId());
        statement.setString(6, event.action());
        statement.setString(7, snapshot(event.before()));
        statement.setString(8, snapshot(event.after()));
        statement.setString(9, correlation(event.correlationId()).toString());
        statement.setObject(10, OffsetDateTime.now(ZoneOffset.UTC));
        statement.setString(11, mapper.writeValueAsString(context));
        statement.setString(12, address);
        statement.setString(13, event.origin().module().code());
    }

    private String snapshot(JsonNode value) throws JsonProcessingException {
        return value == null ? null : mapper.writeValueAsString(AuditSnapshotSanitizer.sanitize(value));
    }

    private UUID correlation(UUID supplied) {
        if (supplied != null) {
            transactions.putResource(CORRELATION_KEY, supplied);
            return supplied;
        }
        var current = (UUID) transactions.getResource(CORRELATION_KEY);
        if (current != null) return current;
        UUID generated = UUID.randomUUID();
        transactions.putResource(CORRELATION_KEY, generated);
        return generated;
    }
}
