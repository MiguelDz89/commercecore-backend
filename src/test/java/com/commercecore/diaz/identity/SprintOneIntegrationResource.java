package com.commercecore.diaz.identity;

import com.commercecore.diaz.audit.support.P1AuditDatabaseResource;
import com.commercecore.diaz.audit.support.P1AuditTestProfile;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.util.HashMap;
import java.util.Map;

/** Exclusively test-owned services; never points at a persistent database. */
public class SprintOneIntegrationResource implements QuarkusTestResourceLifecycleManager {
    static String jdbc, username, password, runtimePassword, issuer, postgresId;
    private final P1AuditDatabaseResource postgres = new P1AuditDatabaseResource();
    private final KeycloakRealmResource keycloak=new KeycloakRealmResource();
    @Override public Map<String,String> start() {
        try {
            var settings = new HashMap<>(postgres.start());
            postgresId = postgres.containerId();
            jdbc = settings.remove("p12.fixture.url");
            username = settings.remove("p12.fixture.user");
            password = settings.remove("p12.fixture.password");
            runtimePassword = settings.get("quarkus.datasource.password");
            settings.putAll(keycloak.start());
            issuer = settings.get("quarkus.oidc.auth-server-url");
            settings.putAll(new P1AuditTestProfile().getConfigOverrides());
            settings.put("quarkus.datasource.jdbc.acquisition-timeout","3S");
            settings.put("quarkus.datasource.jdbc.url", settings.get("quarkus.datasource.jdbc.url")
                    .replace("connectTimeout=5&socketTimeout=20", "connectTimeout=2&socketTimeout=3"));
            return settings;
        } catch(RuntimeException e) { stop(); throw e; }
    }
    @Override public void stop() {
        try { keycloak.stop(); } finally { postgres.stop(); }
    }
}
