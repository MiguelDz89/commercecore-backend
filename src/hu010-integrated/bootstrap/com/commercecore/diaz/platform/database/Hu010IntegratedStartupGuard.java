package com.commercecore.diaz.platform.database;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/** Also refuses Quarkus startup if an entry point other than the packaged main is used. */
@ApplicationScoped
public class Hu010IntegratedStartupGuard {
    void refuse(@Observes StartupEvent event) {
        throw new IllegalStateException(Hu010IntegratedMain.BLOCKED);
    }
}
