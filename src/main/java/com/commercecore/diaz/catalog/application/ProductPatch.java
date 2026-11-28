package com.commercecore.diaz.catalog.application;
import java.util.UUID;
import java.util.Map;
import java.util.List;
public record ProductPatch(long version,boolean namePresent,String name,boolean descriptionPresent,String description,
                           boolean categoryPresent,UUID categoryId,String baseUnit,Boolean fractionalQuantitiesEnabled,
                           Map<String,String> attributes,List<UUID> secondaryCategoryIds,
                           String sku,boolean brandPresent,String brand) {
    public ProductPatch(long version,boolean namePresent,String name,boolean descriptionPresent,String description,
                        boolean categoryPresent,UUID categoryId,String baseUnit,Boolean fractional,Map<String,String> attributes) {
        this(version,namePresent,name,descriptionPresent,description,categoryPresent,categoryId,baseUnit,fractional,
                attributes,null,null,false,null);
    }
}
