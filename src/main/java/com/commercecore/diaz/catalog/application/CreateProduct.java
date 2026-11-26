package com.commercecore.diaz.catalog.application;

import com.commercecore.diaz.catalog.domain.Product;
import java.util.Map;
import java.util.List;
import java.util.UUID;

public record CreateProduct(UUID categoryId, String sku, String name, String description,
                            String baseUnit, boolean fractionalQuantitiesEnabled,
                            Product.Type type, UUID parentId, Map<String, String> attributes,List<UUID> secondaryCategoryIds) {
    public CreateProduct(UUID categoryId,String sku,String name,String description,String baseUnit,boolean fractional,
                         Product.Type type,UUID parentId,Map<String,String> attributes) {
        this(categoryId,sku,name,description,baseUnit,fractional,type,parentId,attributes,null);
    }

    public CreateProduct {
        if(type==Product.Type.VARIANT && secondaryCategoryIds!=null)
            throw new IllegalArgumentException("Secondary categories are unavailable for variants");
        secondaryCategoryIds=Product.secondaryCategories(type,categoryId,secondaryCategoryIds);
        attributes = Product.variantAttributes(type, parentId, attributes);
        Product.requireSku(type, sku);
        Product.requireName(name);
        Product.requireBaseUnit(baseUnit);
    }
}
