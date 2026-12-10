package com.commercecore.diaz.identity;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;

import com.commercecore.diaz.audit.support.P1AuditDatabaseResource;
import com.commercecore.diaz.audit.support.P1AuditFixtures;
import com.commercecore.diaz.audit.support.P1AuditTestProfile;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestProfile(P1AuditTestProfile.class)
@QuarkusTestResource(value = P1AuditDatabaseResource.class, restrictToAnnotatedClass = true)
@QuarkusTestResource(value = SignedJwtIssuerResource.class, restrictToAnnotatedClass = true)
class Hu010R2OrdinaryRoutesTest {
    @Inject ObjectMapper json;
    @Inject P1AuditFixtures fixture;

    @Test void v8BootWithoutCandidateContainsNoCandidateRoutesOrSchema() throws Exception {
        try (var connection = fixture.open(); var q = connection.createStatement(); var r = q.executeQuery("""
                SELECT max(installed_rank), to_regprocedure('public.hu010_write_values(uuid,uuid,bigint,jsonb)') IS NULL
                FROM flyway_schema_history WHERE success
                """)) {
            assertTrue(r.next());
            assertEquals(8, r.getInt(1));
            assertTrue(r.getBoolean(2));
        }
        var config = given().accept("application/json").get("/q/openapi").then().statusCode(200).extract().asString();
        var paths = json.readTree(config).path("paths");
        assertTrue(paths.has("/api/v1/tenants/{tenantId}/products"));
        assertFalse(paths.has("/api/v1/tenants/{tenantId}/attributes"));
        assertFalse(paths.has("/api/v1/tenants/{tenantId}/products/{productId}/attributes"));
        var tenant = "/api/v1/tenants/" + UUID.randomUUID();
        given().get(tenant + "/attributes").then().statusCode(404);
        given().get(tenant + "/products/" + UUID.randomUUID() + "/attributes").then().statusCode(404);
    }
}
