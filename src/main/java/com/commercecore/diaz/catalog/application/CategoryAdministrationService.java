package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.audit.application.CategoryAuditEvent;
import com.commercecore.diaz.audit.application.CategoryAuditRecorder;
import com.commercecore.diaz.catalog.application.port.CategoryStore;
import com.commercecore.diaz.catalog.domain.Category;
import com.commercecore.diaz.identity.application.ActiveAccountQuery;
import com.commercecore.diaz.identity.application.TenantAuthorization;
import com.commercecore.diaz.identity.application.TenantPermissionDecision;
import com.commercecore.diaz.tenant.application.TenantStatusQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@ApplicationScoped
public class CategoryAdministrationService implements CategoryAdministration {
    private final CategoryStore store;
    private final TenantAuthorization authorization;
    private final TenantStatusQuery tenants;
    private final ActiveAccountQuery accounts;
    private final CategoryAuditRecorder audit;
    public CategoryAdministrationService(CategoryStore store,TenantAuthorization authorization,TenantStatusQuery tenants,
                                         ActiveAccountQuery accounts,CategoryAuditRecorder audit) {
        this.store=store;this.authorization=authorization;this.tenants=tenants;this.accounts=accounts;this.audit=audit;
    }
    @Override @Transactional public List<Category> list(UUID tenant,int offset,int limit,String search) {
        if(offset<0 || limit<1 || limit>100 || (search!=null && search.length()>200)) throw new IllegalArgumentException("Invalid pagination or search");
        authorize(tenant,"CATEGORY_READ");
        return store.list(tenant,offset,limit,search==null?"":search);
    }
    @Override @Transactional public Category get(UUID tenant,UUID id) {
        authorize(tenant,"CATEGORY_READ");return require(tenant,id);
    }
    @Override @Transactional public Category create(UUID tenant,String code,String name,String description,UUID parent,Integer order) {
        authorize(tenant,"CATEGORY_CREATE");
        if(code==null || code.isBlank() || code.length()>80 || name==null || name.isBlank() || name.length()>160)
            throw new IllegalArgumentException("Invalid category");
        if(parent!=null) require(tenant,parent);
        store.lockHierarchy(tenant);
        UUID actor=authorize(tenant,"CATEGORY_CREATE");
        if(parent!=null) requireActiveParent(tenant,parent);
        if(order!=null && order<0) throw new IllegalArgumentException("Invalid presentation order");
        if(!store.fitsHierarchy(tenant,null,parent)) throw new CategoryConflictException("Invalid hierarchy");
        Category created=store.insert(tenant,code,name,description,parent,order);
        audit.record(new CategoryAuditEvent(tenant,actor,created.id(),CategoryAuditEvent.Action.CREATED,null,snapshot(created)));
        return created;
    }
    @Override @Transactional public Category update(UUID tenant,UUID id,CategoryPatch patch) {
        authorize(tenant,"CATEGORY_UPDATE");
        Objects.requireNonNull(patch,"patch");
        require(tenant,id);
        if(!patch.namePresent() && !patch.descriptionPresent() && !patch.parentPresent() && !patch.orderPresent()) throw new IllegalArgumentException("Empty change");
        if(patch.parentPresent() && patch.parentId()!=null) require(tenant,patch.parentId());
        store.lockHierarchy(tenant);
        UUID actor=authorize(tenant,"CATEGORY_UPDATE");
        Category old=require(tenant,id);
        checkVersion(old,patch.version());
        UUID parent=patch.parentPresent()?patch.parentId():old.parentId();
        if(!Objects.equals(parent,old.parentId())) {
            if(parent!=null) requireActiveParent(tenant,parent);
            if(!store.fitsHierarchy(tenant,id,parent)) throw new CategoryConflictException("Invalid hierarchy");
        }
        Category desired=new Category(old.id(),old.tenantId(),parent,old.code(),patch.namePresent()?patch.name():old.name(),
                patch.descriptionPresent()?patch.description():old.description(),old.status(),old.createdAt(),old.updatedAt(),patch.orderPresent()?patch.presentationOrder():old.presentationOrder(),old.version());
        Category updated=store.save(desired);
        audit.record(new CategoryAuditEvent(tenant,actor,id,CategoryAuditEvent.Action.UPDATED,snapshot(old),snapshot(updated)));
        return updated;
    }
    @Override @Transactional public Category deactivate(UUID tenant,UUID id,long version) { return transition(tenant,id,version,Category.Status.ACTIVE,Category.Status.INACTIVE); }
    @Override @Transactional public Category reactivate(UUID tenant,UUID id,long version) { return transition(tenant,id,version,Category.Status.INACTIVE,Category.Status.ACTIVE); }
    private Category transition(UUID tenant,UUID id,long version,Category.Status expected,Category.Status next) {
        authorize(tenant,"CATEGORY_UPDATE");
        require(tenant,id);
        store.lockHierarchy(tenant);
        UUID actor=authorize(tenant,"CATEGORY_UPDATE");
        Category old=require(tenant,id);
        checkVersion(old,version);
        if(old.status()!=expected) throw new CategoryConflictException("Invalid category transition");
        if(next==Category.Status.ACTIVE && old.parentId()!=null) requireActiveParent(tenant,old.parentId());
        if(next==Category.Status.INACTIVE && store.hasActiveChildren(tenant,id)) throw new CategoryConflictException("Active child categories exist");
        Category updated=store.save(new Category(old.id(),old.tenantId(),old.parentId(),old.code(),old.name(),old.description(),next,old.createdAt(),old.updatedAt(),old.presentationOrder(),old.version()));
        audit.record(new CategoryAuditEvent(tenant,actor,id,next==Category.Status.ACTIVE?CategoryAuditEvent.Action.REACTIVATED:CategoryAuditEvent.Action.DEACTIVATED,snapshot(old),snapshot(updated)));
        return updated;
    }
    @Override @Transactional public void delete(UUID tenant,UUID id,long version) {
        authorize(tenant,"CATEGORY_DELETE");
        require(tenant,id);
        store.lockHierarchy(tenant);
        UUID actor=authorize(tenant,"CATEGORY_DELETE");
        Category old=require(tenant,id);
        checkVersion(old,version);
        if(store.hasLiveDependencies(tenant,id)) throw new CategoryConflictException("Category has active dependencies");
        Category deleted=store.save(new Category(old.id(),old.tenantId(),old.parentId(),old.code(),old.name(),
                old.description(),Category.Status.DELETED,old.createdAt(),old.updatedAt(),old.presentationOrder(),old.version()));
        audit.record(new CategoryAuditEvent(tenant,actor,id,CategoryAuditEvent.Action.DELETED,snapshot(old),snapshot(deleted)));
    }
    private static void checkVersion(Category category,long version) {
        if(version<0) throw new IllegalArgumentException("Invalid category version");
        if(category.version()!=version) throw new CategoryConflictException("Stale category version");
    }
    private UUID authorize(UUID tenant,String permission) {
        Objects.requireNonNull(tenant,"tenant");
        if(authorization.hasPermission(tenant,permission)!=TenantPermissionDecision.ALLOW
                || tenants.statusOf(tenant)!=TenantStatusQuery.Result.ACTIVE) throw denied();
        return accounts.currentAccountId().orElseThrow(CategoryAdministrationService::denied);
    }
    private Category require(UUID tenant,UUID id) { return store.find(tenant,Objects.requireNonNull(id,"id")).filter(category -> category.status()!=Category.Status.DELETED).orElseThrow(CategoryAdministrationService::denied); }
    private void requireActiveParent(UUID tenant,UUID id) {
        Category parent=require(tenant,id);if(parent.status()!=Category.Status.ACTIVE) throw new CategoryConflictException("Parent unavailable");
    }
    private static SecurityException denied(){return new SecurityException("Category unavailable");}
    private static CategoryAuditEvent.Snapshot snapshot(Category c) {return new CategoryAuditEvent.Snapshot(c.code(),c.name(),c.description(),c.parentId(),c.status().name(),c.presentationOrder(),c.version());}
}
