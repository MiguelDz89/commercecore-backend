package com.commercecore.diaz.catalog.api.dto;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
@Schema(description="PATCH parcial: omitir un campo lo conserva; null elimina descripción o padre",example="{\"version\":0,\"name\":\"Repuestos\",\"parentCategoryId\":null}")
public record CategoryPatchRequest(@Schema(required=true,minimum="0") long version,String name,String description,UUID parentCategoryId,
                                   @Schema(minimum="0") Integer presentationOrder) { }
