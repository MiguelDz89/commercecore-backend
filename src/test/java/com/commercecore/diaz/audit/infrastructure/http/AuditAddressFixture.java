package com.commercecore.diaz.audit.infrastructure.http;

import com.commercecore.diaz.audit.application.AuditEventWriter;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;

@ApplicationScoped
public class AuditAddressFixture {
    private final AuditRequestPeer peer;
    private final AuditEventWriter writer;

    public AuditAddressFixture(AuditRequestPeer peer, AuditEventWriter writer) {
        this.peer = peer;
        this.writer = writer;
    }

    @ActivateRequestContext
    public void writeFromLiteral(String address, AuditEventWriter.Event event) {
        peer.capture(address);
        QuarkusTransaction.requiringNew().run(() -> writer.write(event));
    }
}
