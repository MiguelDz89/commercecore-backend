package com.commercecore.diaz.audit.infrastructure.http;

import io.vertx.core.http.HttpServerRequest;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

@ApplicationScoped
public class AuditPeerFilter {
    private final AuditRequestPeer peer;
    private final boolean directPeer;

    public AuditPeerFilter(AuditRequestPeer peer,
                           @ConfigProperty(name = "commercecore.audit.direct-peer", defaultValue = "false")
                           boolean directPeer) {
        this.peer = peer;
        this.directPeer = directPeer;
    }

    @ServerRequestFilter
    public void capture(HttpServerRequest request) {
        if (!directPeer) return;
        var remote = request.connection().remoteAddress();
        if (remote != null) peer.capture(remote.hostAddress());
    }
}
