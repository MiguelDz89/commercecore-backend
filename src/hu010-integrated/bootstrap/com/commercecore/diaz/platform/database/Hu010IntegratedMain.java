package com.commercecore.diaz.platform.database;

import io.quarkus.runtime.annotations.QuarkusMain;

/** The packaged candidate has no executable integrated startup path in U1. */
@QuarkusMain
public final class Hu010IntegratedMain {
    static final String BLOCKED = "HU-010 integrated startup blocked: V11 and U2/U3 capabilities are unavailable.";

    private Hu010IntegratedMain() {
    }

    public static void main(String[] args) {
        System.err.println(BLOCKED);
        System.exit(1);
    }
}
