package com.commercecore.diaz.catalog.application;
import java.util.UUID;
public record CategoryPatch(long version, boolean namePresent,String name,boolean descriptionPresent,String description,
                            boolean parentPresent,UUID parentId,boolean orderPresent,Integer presentationOrder) { }
