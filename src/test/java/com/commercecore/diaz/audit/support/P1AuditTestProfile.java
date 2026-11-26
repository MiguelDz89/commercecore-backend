package com.commercecore.diaz.audit.support;

import io.quarkus.test.junit.QuarkusTestProfile;
import java.util.Map;

public class P1AuditTestProfile implements QuarkusTestProfile {
    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(
                "quarkus.datasource.devservices.enabled", "false",
                "quarkus.flyway.migrate-at-start", "false",
                "quarkus.flyway.validate-at-start", "false",
                "commercecore.audit.direct-peer", "true");
    }
}
