package com.commercecore.diaz.identity;

import com.commercecore.diaz.audit.support.P1AuditTestProfile;
import java.util.HashMap;
import java.util.Map;

public class Hu010R2Profile extends P1AuditTestProfile {
    @Override public Map<String, String> getConfigOverrides() {
        var properties = new HashMap<>(super.getConfigOverrides());
        properties.put("commercecore.hu010.candidate", "true");
        properties.put("quarkus.keycloak.devservices.enabled", "false");
        return properties;
    }
}
