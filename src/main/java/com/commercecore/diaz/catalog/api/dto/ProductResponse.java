package com.commercecore.diaz.catalog.api.dto;
import com.commercecore.diaz.catalog.domain.Product;
import java.time.Instant;
import java.util.Map;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;
public record ProductResponse(UUID productId,UUID tenantId,UUID categoryId,String sku,String name,String description,
                              Product.Status status,long version,Instant createdAt,Instant updatedAt,String baseUnit,
                              boolean fractionalQuantitiesEnabled,Product.Type type,UUID parentId,Map<String,String> attributes,
                              @JsonInclude(JsonInclude.Include.NON_NULL) List<UUID> secondaryCategoryIds,
                              @JsonInclude(JsonInclude.Include.NON_NULL) String brand) {
    public static ProductResponse from(Product p){return new ProductResponse(p.id(),p.tenantId(),p.categoryId(),p.sku(),p.name(),
            p.description(),p.status(),p.version(),p.createdAt(),p.updatedAt(),p.baseUnit(),p.fractionalQuantitiesEnabled(),
            p.type(),p.parentId(),p.attributes(),p.type()==Product.Type.VARIANT?null:p.secondaryCategoryIds(),p.brand());}
}
