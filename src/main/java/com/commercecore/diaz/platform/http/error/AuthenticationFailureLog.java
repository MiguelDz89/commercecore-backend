package com.commercecore.diaz.platform.http.error;

import io.quarkus.security.spi.runtime.AuthenticationFailureEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.jboss.logging.Logger;

@ApplicationScoped
public class AuthenticationFailureLog {
    private static final Logger LOG = Logger.getLogger(AuthenticationFailureLog.class);

    void logFailure(@Observes AuthenticationFailureEvent event) {
        LOG.warn("HTTP authentication failed");
    }
}
