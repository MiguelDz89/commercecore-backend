package com.commercecore.diaz.audit.support;

import jakarta.enterprise.context.ApplicationScoped;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.eclipse.microprofile.config.ConfigProvider;

@ApplicationScoped
public class P1AuditFixtures {
    public Connection open() throws SQLException {
        var config = ConfigProvider.getConfig();
        String url = config.getValue("p12.fixture.url", String.class);
        if (!url.matches("jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/p12_audit_ephemeral\\?.+")) {
            throw new IllegalStateException("Expected isolated P1.2 fixture database");
        }
        return DriverManager.getConnection(url,
                config.getValue("p12.fixture.user", String.class), config.getValue("p12.fixture.password", String.class));
    }
}
