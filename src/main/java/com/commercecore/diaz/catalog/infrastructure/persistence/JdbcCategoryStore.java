package com.commercecore.diaz.catalog.infrastructure.persistence;

import com.commercecore.diaz.catalog.application.CategoryConflictException;
import com.commercecore.diaz.catalog.application.port.CategoryStore;
import com.commercecore.diaz.catalog.domain.Category;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

@ApplicationScoped
@Transactional(Transactional.TxType.MANDATORY)
public class JdbcCategoryStore implements CategoryStore {
    private final DataSource source;
    public JdbcCategoryStore(DataSource source) { this.source=source; }
    private static final String FIELDS="category_id,tenant_id,parent_category_id,code,name,description,status,presentation_order,version,created_at,updated_at";
    @Override public void lockHierarchy(UUID tenant) {
        try(var c=source.getConnection()) {
            try(var s=c.prepareStatement("SHOW transaction_isolation");var r=s.executeQuery()) {
                if(!r.next() || !"read committed".equalsIgnoreCase(r.getString(1)))
                    throw new IllegalStateException("Category hierarchy requires READ COMMITTED");
            }
            String previous;
            try(var s=c.prepareStatement("SELECT current_setting('lock_timeout')");var r=s.executeQuery()) {
                if(!r.next()) throw new SQLException("Missing lock timeout"); previous=r.getString(1);
            }
            try(var s=c.prepareStatement("SELECT set_config('lock_timeout',?,true)")) { s.setString(1,"3s"); s.execute(); }
            try(var s=c.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended('commercecore:catalog:category:' || ?,0))")) {
                s.setString(1,tenant.toString()); s.execute();
            }
            try(var s=c.prepareStatement("SELECT set_config('lock_timeout',?,true)")) { s.setString(1,previous); s.execute(); }
        } catch(SQLException e) {
            if("55P03".equals(e.getSQLState()) || "40P01".equals(e.getSQLState()) || "40001".equals(e.getSQLState()))
                throw new CategoryConflictException("Concurrent category modification",e);
            throw failure(e);
        }
    }
    @Override public Optional<Category> find(UUID tenant,UUID id) {
        try(var c=source.getConnection();var s=c.prepareStatement("SELECT "+FIELDS+" FROM category WHERE tenant_id=? AND category_id=?")) {
            s.setObject(1,tenant);s.setObject(2,id);try(var r=s.executeQuery()) { return r.next()?Optional.of(row(r)):Optional.empty(); }
        } catch(SQLException e) { throw failure(e); }
    }
    @Override public List<Category> list(UUID tenant,int offset,int limit,String search) {
        try(var c=source.getConnection();var s=c.prepareStatement("SELECT "+FIELDS+" FROM category WHERE tenant_id=? AND status<>'DELETED' AND (strpos(lower(name),lower(?))>0 OR strpos(lower(code),lower(?))>0) ORDER BY lower(name),category_id LIMIT ? OFFSET ?")) {
            s.setObject(1,tenant);s.setString(2,search);s.setString(3,search);s.setInt(4,limit);s.setInt(5,offset);
            var result=new ArrayList<Category>();try(var r=s.executeQuery()) { while(r.next()) result.add(row(r)); } return List.copyOf(result);
        } catch(SQLException e) { throw failure(e); }
    }
    @Override public boolean fitsHierarchy(UUID tenant,UUID id,UUID parent) {
        try(var c=source.getConnection();var s=c.prepareStatement("""
                WITH RECURSIVE input AS (SELECT CAST(? AS uuid) AS tenant, CAST(? AS uuid) AS id, CAST(? AS uuid) AS parent),
                ancestors(id,depth) AS (
                  SELECT parent,1 FROM input WHERE parent IS NOT NULL
                  UNION ALL
                  SELECT c.parent_category_id,a.depth+1 FROM ancestors a JOIN category c ON c.category_id=a.id
                  CROSS JOIN input i WHERE c.tenant_id=i.tenant AND c.parent_category_id IS NOT NULL AND a.depth<4
                ),
                descendants(id,depth) AS (
                  SELECT id,1 FROM input
                  UNION ALL
                  SELECT c.category_id,d.depth+1 FROM descendants d JOIN category c ON c.parent_category_id=d.id
                  CROSS JOIN input i WHERE c.tenant_id=i.tenant AND d.depth<4
                )
                SELECT NOT EXISTS(SELECT 1 FROM ancestors a CROSS JOIN input i WHERE a.id=i.id)
                  AND COALESCE((SELECT max(depth) FROM ancestors),0)+(SELECT max(depth) FROM descendants)<=3
                """)) {
            s.setObject(1,tenant);s.setObject(2,id);s.setObject(3,parent);
            try(var r=s.executeQuery()){r.next();return r.getBoolean(1);}
        } catch(SQLException e) { throw failure(e); }
    }
    @Override public boolean hasLiveDependencies(UUID tenant,UUID id) {
        try(var c=source.getConnection();var s=c.prepareStatement("""
                SELECT EXISTS(SELECT 1 FROM category WHERE tenant_id=? AND parent_category_id=? AND status<>'DELETED')
                    OR EXISTS(SELECT 1 FROM product p WHERE p.tenant_id=? AND p.status<>'ARCHIVED'
                          AND (p.category_id=? OR EXISTS(SELECT 1 FROM product_secondary_category sc
                               WHERE sc.tenant_id=p.tenant_id AND sc.product_id=p.product_id AND sc.category_id=?)))
                """)) {
            s.setObject(1,tenant);s.setObject(2,id);s.setObject(3,tenant);s.setObject(4,id);s.setObject(5,id);
            try(var r=s.executeQuery()){r.next();return r.getBoolean(1);}
        } catch(SQLException e) { throw failure(e); }
    }
    @Override public boolean hasActiveChildren(UUID tenant,UUID id) {
        try(var c=source.getConnection();var s=c.prepareStatement("SELECT EXISTS(SELECT 1 FROM category WHERE tenant_id=? AND parent_category_id=? AND status='ACTIVE')")) {
            s.setObject(1,tenant);s.setObject(2,id);try(var r=s.executeQuery()){r.next();return r.getBoolean(1);}
        } catch(SQLException e) { throw failure(e); }
    }
    @Override public Category insert(UUID tenant,String code,String name,String description,UUID parent,Integer order) {
        try(var c=source.getConnection();var s=c.prepareStatement("INSERT INTO category(tenant_id,code,name,description,parent_category_id,status,presentation_order) VALUES (?,?,btrim(?, chr(32)||chr(9)||chr(10)||chr(11)||chr(12)||chr(13)),?,?,'ACTIVE',?) ON CONFLICT (tenant_id,code) DO NOTHING RETURNING "+FIELDS)) {
            s.setObject(1,tenant);s.setString(2,code);s.setString(3,name);s.setString(4,description);s.setObject(5,parent);s.setObject(6,order);
            try(var r=s.executeQuery()){if(!r.next()) throw new CategoryConflictException("Category code already exists");return row(r);}
        } catch(SQLException e) { throw failure(e); }
    }
    @Override public Category save(Category category) {
        try(var c=source.getConnection();var s=c.prepareStatement("UPDATE category SET name=btrim(?, chr(32)||chr(9)||chr(10)||chr(11)||chr(12)||chr(13)),description=?,parent_category_id=?,status=?,presentation_order=?,version=version+1,updated_at=clock_timestamp() WHERE tenant_id=? AND category_id=? AND version=? AND status<>'DELETED' RETURNING "+FIELDS)) {
            s.setString(1,category.name());s.setString(2,category.description());s.setObject(3,category.parentId());s.setString(4,category.status().name());
            s.setObject(5,category.presentationOrder());s.setObject(6,category.tenantId());s.setObject(7,category.id());s.setLong(8,category.version());try(var r=s.executeQuery()){if(!r.next())throw new CategoryConflictException("Stale category version");return row(r);}
        } catch(SQLException e) { throw failure(e); }
    }
    private static Category row(ResultSet r) throws SQLException {
        return new Category(r.getObject("category_id",UUID.class),r.getObject("tenant_id",UUID.class),r.getObject("parent_category_id",UUID.class),
                r.getString("code"),r.getString("name"),r.getString("description"),Category.Status.valueOf(r.getString("status")),
                r.getObject("created_at",OffsetDateTime.class).toInstant(),r.getObject("updated_at",OffsetDateTime.class).toInstant(),
                r.getObject("presentation_order",Integer.class),r.getLong("version"));
    }
    private static RuntimeException failure(SQLException e) {
        if("23505".equals(e.getSQLState())) return new CategoryConflictException("Category name already exists",e);
        return new IllegalStateException("Category persistence failed",e);
    }
}
