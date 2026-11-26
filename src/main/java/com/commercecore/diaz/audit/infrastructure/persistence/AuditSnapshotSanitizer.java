package com.commercecore.diaz.audit.infrastructure.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class AuditSnapshotSanitizer {
    private static final String REDACTED = "[REDACTED]";
    private static final Pattern FIELD_SEPARATOR = Pattern.compile("[^a-z0-9]");
    private static final Set<String> SECRET_FIELDS = Set.of(
            "authorization", "password", "passwd", "credential", "credentials", "secret", "clientsecret",
            "token", "accesstoken", "refreshtoken", "idtoken", "jwt", "apikey", "privatekey", "cookie", "setcookie");
    private static final Pattern CREDENTIAL_TEXT = Pattern.compile(
            "(?i)\\b(?:Bearer|Basic)\\h+[A-Z0-9_~+/=.-]+|"
            + "(?:\\b|(?<=_))eyJ[A-Za-z0-9_-]*+\\.[A-Za-z0-9_-]*+\\.[A-Za-z0-9_-]*+(?:\\.[A-Za-z0-9_-]*+\\.[A-Za-z0-9_-]*+)?|"
            + "\\b[a-z][a-z0-9+.-]*://[^\\s/@]+:[^\\s/@]+@|"
            + "\\b(?:password|passwd|client[-_ ]?secret|api[-_ ]?key|access[-_ ]?token|refresh[-_ ]?token)"
            + "\\h*[:=]\\h*(?:\"[^\"\\r\\n]*\"|'[^'\\r\\n]*'|[^\\s,;]+)", Pattern.UNICODE_CASE);

    private AuditSnapshotSanitizer() { }

    static JsonNode sanitize(JsonNode node) {
        if (node == null) return null;
        var factory = JsonNodeFactory.instance;
        if (node.isObject()) {
            var safe = factory.objectNode();
            node.fields().forEachRemaining(field -> {
                String key = field.getKey();
                String normalized = FIELD_SEPARATOR.matcher(key.toLowerCase(Locale.ROOT)).replaceAll("");
                if (CREDENTIAL_TEXT.matcher(key).find()) return;
                safe.set(key, SECRET_FIELDS.contains(normalized) ? factory.textNode(REDACTED) : sanitize(field.getValue()));
            });
            return safe;
        }
        if (node.isArray()) {
            var safe = factory.arrayNode();
            node.forEach(element -> safe.add(sanitize(element)));
            return safe;
        }
        return node.isTextual() ? factory.textNode(CREDENTIAL_TEXT.matcher(node.textValue()).replaceAll(REDACTED)) : node;
    }
}
