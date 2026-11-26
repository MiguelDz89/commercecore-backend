package com.commercecore.diaz.audit.infrastructure.persistence;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import com.commercecore.diaz.audit.application.AuditOrigin;
import com.commercecore.diaz.audit.application.PriceAuditRecorder;
import com.commercecore.diaz.audit.application.ProductCommercialHistoryQuery;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;

@ApplicationScoped
public class JdbcPriceAuditRecorder implements PriceAuditRecorder, ProductCommercialHistoryQuery {
    private final DataSource source;
    private final ObjectMapper mapper;
    private final AuditEventWriter writer;

    public JdbcPriceAuditRecorder(DataSource source, ObjectMapper mapper, AuditEventWriter writer) {
        this.source = source;
        this.mapper = mapper;
        this.writer = writer;
    }

    @Override
    public void sale(UUID tenant, UUID actor, UUID product, SaleSnapshot before, SaleSnapshot after) {
        record(tenant, actor, "PRODUCT", product, "PRODUCT_SALE_PRICES_UPDATED", "PRODUCT_PRICE_UPDATE", before, after);
    }

    @Override
    public void cost(UUID tenant, UUID actor, UUID product, CostSnapshot before, CostSnapshot after) {
        record(tenant, actor, "PRODUCT", product, "PRODUCT_COST_UPDATED", "PRODUCT_COST_UPDATE", before, after);
    }

    @Override
    public void exchangeRate(UUID tenant, UUID actor, UUID rate, ExchangeRateSnapshot before, ExchangeRateSnapshot after) {
        record(tenant, actor, "PURCHASE_EXCHANGE_RATE", rate, "PURCHASE_EXCHANGE_RATE_UPDATED",
                "PURCHASE_EXCHANGE_RATE_UPDATE", before, after);
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public boolean hasPriceHistory(UUID tenantId, UUID productId) {
        String sql = """
                SELECT EXISTS (
                    SELECT 1 FROM audit_event WHERE tenant_id=? AND entity_type='PRODUCT' AND entity_id=?
                     AND action IN ('PRODUCT_SALE_PRICES_UPDATED','PRODUCT_COST_UPDATED')
                )
                """;
        try (var connection = source.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setObject(1, tenantId);
            statement.setObject(2, productId);
            try (var result = statement.executeQuery()) {
                result.next();
                return result.getBoolean(1);
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Unable to check commercial history", error);
        }
    }

    private void record(UUID tenant, UUID actor, String entityType, UUID entityId, String action, String permission,
                        Object before, Object after) {
        writer.write(new AuditEventWriter.Event(tenant, actor, AuditOrigin.tenant(AuditOrigin.Module.CATALOG, permission),
                entityType, entityId, action, before == null ? null : mapper.valueToTree(before), mapper.valueToTree(after), null));
    }
}
