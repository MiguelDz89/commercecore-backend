package com.commercecore.diaz.identity;

import com.commercecore.diaz.audit.support.P1AuditDatabaseResource;
import com.commercecore.diaz.audit.support.P1AuditTestProfile;
import io.quarkus.test.junit.TestProfile;
import com.commercecore.diaz.platform.http.error.AuthenticationFailureLog;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Filter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestProfile(P1AuditTestProfile.class)
@io.quarkus.test.common.QuarkusTestResource(value = P1AuditDatabaseResource.class, restrictToAnnotatedClass = true)
@QuarkusTestResource(value = SignedJwtIssuerResource.class, restrictToAnnotatedClass = true)
class SignedJwtNegativeTest {
    private static final String PATH = "/test-only-platform-authorization";
    private static final List<String> SENSITIVE_LOGGERS = List.of(
            "io.quarkus.oidc.runtime.OidcProvider",
            "io.quarkus.oidc.runtime.OidcProviderClientImpl",
            "io.quarkus.oidc.runtime.OidcUtils");

    @BeforeAll
    static void sensitiveLoggersAreDisabled() {
        for (String category : SENSITIVE_LOGGERS) {
            assertFalse(Logger.getLogger(category).isLoggable(Level.WARNING), "OIDC detail logger must be disabled");
        }
    }

    @Test
    void validSignedTokenIsAccepted() {
        long now = Instant.now().getEpochSecond();
        request(SignedJwtIssuerResource.token(SignedJwtIssuerResource.issuer, true, now + 300, now), 200);
    }

    @Test
    void signedTokenWithoutSubjectIsRejected() {
        long now = Instant.now().getEpochSecond();
        request(SignedJwtIssuerResource.token(SignedJwtIssuerResource.issuer, false, now + 300, now), 401);
    }

    @Test
    void expiredSignedTokenIsRejectedAndReportedWithoutSensitiveDetails() {
        long now = Instant.now().getEpochSecond();
        request(SignedJwtIssuerResource.token(SignedJwtIssuerResource.issuer, true, now - 3600, now - 7200), 401);
    }

    @Test
    void wrongIssuerWithSameTrustedKeyAndClaimsIsRejected() {
        long now = Instant.now().getEpochSecond();
        request(SignedJwtIssuerResource.token(SignedJwtIssuerResource.issuer, true, now + 300, now), 200);
        request(SignedJwtIssuerResource.token(SignedJwtIssuerResource.issuer + "/wrong", true, now + 300, now), 401);
    }

    @Test
    void missingTokenIsRejectedWithBearerChallenge() {
        request(null, 401);
    }

    @Test
    void invalidSignatureIsRejectedWithoutLoggingTokenDetails() {
        request(SignedJwtIssuerResource.tokenWithInvalidSignature(Instant.now().getEpochSecond()), 401);
    }

    @Test
    void unknownSigningKeyIsRejectedWithoutLoggingTokenDetails() {
        request(SignedJwtIssuerResource.tokenWithUnknownSigningKey(Instant.now().getEpochSecond()), 401);
    }

    @Test
    void wrongAudienceIsRejectedWithoutLoggingTokenDetails() {
        request(SignedJwtIssuerResource.tokenWithDifferentAudience(Instant.now().getEpochSecond()), 401);
    }

    private static void request(String token, int expected) {
        var records = new ConcurrentLinkedQueue<LogRecord>();
        var sensitiveMarkers = token == null
                ? List.of("test-subject")
                : List.of(token, token.split("\\.")[1], "test-subject");
        var capture = new Handler() {
            @Override public void publish(LogRecord record) { records.add(record); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        Logger root = Logger.getLogger("");
        var originalFilters = new LinkedHashMap<Handler, Filter>();
        // Keep a regression from writing synthetic token values to any existing root sink.
        for (Handler handler : root.getHandlers()) {
            Filter original = handler.getFilter();
            originalFilters.put(handler, original);
            handler.setFilter(record -> !containsSensitiveMaterial(record, sensitiveMarkers)
                    && (original == null || original.isLoggable(record)));
        }
        root.addHandler(capture);
        try {
            var pending = given();
            if (token != null) pending.auth().oauth2(token);
            var response = pending.when().get(PATH).then().statusCode(expected);
            if (expected == 401) response.header("WWW-Authenticate", startsWith("Bearer"));
            assertTrue(records.stream().noneMatch(record -> containsSensitiveMaterial(record, sensitiveMarkers)),
                    "Token and subject must be absent from messages, parameters and exceptions");
            assertTrue(records.stream().noneMatch(record -> SENSITIVE_LOGGERS.contains(record.getLoggerName())),
                    "OIDC detail records must not reach a log sink");
            var failures = records.stream()
                    .filter(record -> AuthenticationFailureLog.class.getName().equals(record.getLoggerName()))
                    .toList();
            if (expected == 401 && token != null) {
                assertFalse(failures.isEmpty(), "Safe rejection signal must reach the log sink");
            }
            assertTrue(failures.stream().allMatch(record -> record.getLevel().intValue() == Level.WARNING.intValue()
                    && "HTTP authentication failed".equals(record.getMessage())
                    && record.getParameters() == null && record.getThrown() == null),
                    "Rejection record must carry only the fixed message");
        } finally {
            root.removeHandler(capture);
            originalFilters.forEach(Handler::setFilter);
        }
    }

    private static boolean containsSensitiveMaterial(LogRecord record, List<String> markers) {
        var text = new StringBuilder().append(record.getMessage());
        if (record.getParameters() != null) text.append(Arrays.deepToString(record.getParameters()));
        if (record.getThrown() != null) {
            var trace = new StringWriter();
            record.getThrown().printStackTrace(new PrintWriter(trace));
            text.append(trace);
        }
        String details = text.toString();
        return markers.stream().anyMatch(details::contains);
    }
}
