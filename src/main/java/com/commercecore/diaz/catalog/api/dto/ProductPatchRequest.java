package com.commercecore.diaz.catalog.api.dto;
import com.commercecore.diaz.catalog.domain.Product;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
@Schema(description="Versión obligatoria. Omitir campos conserva el valor. Null elimina descripción o marca.",example="{\"version\":0,\"name\":\"Filtro actualizado\"}")
public record ProductPatchRequest(long version,String name,String description,UUID categoryId,
                                  @org.eclipse.microprofile.openapi.annotations.media.Schema(pattern="[A-Z][A-Z0-9_]{0,31}") String baseUnit,
                                  Boolean fractionalQuantitiesEnabled,Map<String,String> attributes, List<UUID> secondaryCategoryIds,
                                  @Schema(description="Editable solo en SIMPLE en DRAFT",pattern="^"+Product.SIMPLE_SKU_FORMAT+"$",minLength=1,maxLength=80) String sku,
                                  @Schema(description="Marca opcional de SIMPLE. Null elimina la marca.") String brand) { }
