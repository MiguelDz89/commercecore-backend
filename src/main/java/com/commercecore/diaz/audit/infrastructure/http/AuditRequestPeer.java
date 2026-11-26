package com.commercecore.diaz.audit.infrastructure.http;

import io.netty.util.NetUtil;
import jakarta.enterprise.context.RequestScoped;

@RequestScoped
public class AuditRequestPeer {
    private String address;

    void capture(String literal) {
        address = validateLiteral(literal);
    }

    public String address() {
        return address;
    }

    static String validateLiteral(String literal) {
        if (literal == null || literal.length() > 45 || literal.indexOf('/') >= 0
                || literal.indexOf('%') >= 0 || literal.indexOf('[') >= 0 || literal.indexOf(']') >= 0) {
            return null;
        }
        return NetUtil.isValidIpV4Address(literal) || NetUtil.isValidIpV6Address(literal) ? literal : null;
    }
}
