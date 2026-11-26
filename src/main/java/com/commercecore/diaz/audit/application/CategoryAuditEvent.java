package com.commercecore.diaz.audit.application;
import java.util.Objects;
import java.util.UUID;
/** Typed snapshots contain only category business fields. */
public record CategoryAuditEvent(UUID tenantId, UUID actorAccountId, UUID categoryId, Action action,
        Snapshot before, Snapshot after) {
    public enum Action {
        CREATED("CATEGORY_CREATE"), UPDATED("CATEGORY_UPDATE"), DEACTIVATED("CATEGORY_UPDATE"),
        REACTIVATED("CATEGORY_UPDATE"), DELETED("CATEGORY_DELETE");

        private final String permission;

        Action(String permission) {
            this.permission = permission;
        }

        public String permission() {
            return permission;
        }
    }
    public record Snapshot(String code, String name, String description, UUID parentCategoryId, String status,
                           Integer presentationOrder, long version) { }
    public CategoryAuditEvent {
        Objects.requireNonNull(tenantId); Objects.requireNonNull(actorAccountId); Objects.requireNonNull(categoryId);
        Objects.requireNonNull(action); Objects.requireNonNull(after);
    }
}
