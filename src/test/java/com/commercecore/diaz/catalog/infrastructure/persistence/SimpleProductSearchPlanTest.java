package com.commercecore.diaz.catalog.infrastructure.persistence;

import com.commercecore.diaz.audit.support.P1AuditDatabaseResource;
import com.commercecore.diaz.catalog.application.SimpleProductSearchQuery;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SimpleProductSearchPlanTest {
    @Test
    void explainActualPageOnTwoDistributions() throws Exception {
        // Do not boot OIDC for a PostgreSQL execution-plan test. Use the same
        // disposable V1–V8 fixture lifecycle as the application tests.
        var db = new P1AuditDatabaseResource();
        try {
            var cfg = db.start();
            var url = cfg.get("p12.fixture.url");
            assertTrue(url.matches("jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/p12_audit_ephemeral\\?.+"));
            for (int volume : new int[]{320, 4800}) {
                UUID tenant=UUID.randomUUID(), root=UUID.randomUUID(), leaf=UUID.randomUUID(), other=UUID.randomUUID();
                try (Connection c=DriverManager.getConnection(url, cfg.get("p12.fixture.user"), cfg.get("p12.fixture.password"))) {
                    execute(c,"INSERT INTO tenant(tenant_id,slug,legal_name,display_name) VALUES (?,?,'Fixture','Fixture')",
                            tenant,"r1-plan-"+tenant);
                    execute(c,"INSERT INTO category(category_id,tenant_id,code,name) VALUES (?,?,'ROOT','Root'),(?,?,'OTHER','Other')",
                            root,tenant,other,tenant);
                    execute(c,"INSERT INTO category(category_id,tenant_id,parent_category_id,code,name) VALUES (?,?,?,'LEAF','Leaf')",
                            leaf,tenant,root);
                    execute(c,"""
                            INSERT INTO product(tenant_id,category_id,sku,name,brand,description)
                            SELECT ?,CASE WHEN i<=? THEN ? ELSE ? END,'P-'||i,'Fixture '||i,
                                   CASE WHEN i%3=0 THEN NULL ELSE 'Marca' END,'Dataset literal %_'
                            FROM generate_series(1,?) AS g(i)
                            """,tenant,volume==320?160:4540,leaf,other,volume);
                    execute(c,"""
                            INSERT INTO product_secondary_category(tenant_id,product_id,category_id)
                            SELECT tenant_id,product_id,? FROM product WHERE tenant_id=? AND category_id=?
                            """,root,tenant,other);
                    try (var s=c.createStatement()) {
                        s.execute("ANALYZE product; ANALYZE product_secondary_category; ANALYZE category");
                    }
                    var query=SimpleProductSearchQuery.parse(Map.of("categoryId",List.of(root.toString()),
                            "q",List.of("%_"),"sort",List.of("category")));
                    var sql=JdbcSimpleProductSearchStore.pageSql(query);
                    try (var s=c.prepareStatement("EXPLAIN (ANALYZE, BUFFERS, TIMING OFF, FORMAT JSON) "+sql)) {
                        JdbcSimpleProductSearchStore.bindPage(s,tenant,query);
                        try (var rows=s.executeQuery()) {
                            assertTrue(rows.next());
                            String json=rows.getString(1);
                            var tree=new ObjectMapper().readTree(json).path(0);
                            assertEquals(21,tree.path("Plan").path("Actual Rows").asInt());
                            assertTrue(tree.has("Execution Time"));
                            System.out.println("R1 synthetic plan rows="+volume+" "+json);
                        }
                    }
                }
            }
        } finally {
            db.stop();
        }
    }

    private static void execute(Connection c,String sql,Object... parameters) throws SQLException {
        try (var s=c.prepareStatement(sql)) {
            for (int i=0;i<parameters.length;i++) s.setObject(i+1,parameters[i]);
            assertTrue(s.executeUpdate()>0);
        }
    }
}
