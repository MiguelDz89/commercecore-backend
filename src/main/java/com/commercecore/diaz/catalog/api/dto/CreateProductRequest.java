package com.commercecore.diaz.catalog.api.dto;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.databind.JsonNode;
import com.commercecore.diaz.catalog.domain.Product;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
public record CreateProductRequest(@NotNull UUID categoryId,
                                   @Schema(implementation=String.class,type=SchemaType.STRING,maxLength=80,description="Obligatorio para tipos vendibles. En SIMPLE, segmentos ASCII alfanuméricos separados por un guion. Omitir para VARIABLE.") JsonNode sku,
                                   @NotBlank @Size(max=200) String name,String description,
                                   @Schema(description="Obligatorio para SIMPLE, incluido el tipo implícito. Enviar UNIT para recuento genérico.")
                                   @jakarta.validation.constraints.Pattern(regexp="[A-Z][A-Z0-9_]{0,31}") String baseUnit,
                                   boolean fractionalQuantitiesEnabled,Product.Type type,UUID parentId,
                                   @Schema(description="Mapa de códigos y valores textuales de la variante",additionalProperties=String.class)
                                   Map<String,JsonNode> attributes, List<@NotNull UUID> secondaryCategoryIds,
                                   @Schema(implementation=String.class,type=SchemaType.STRING,description="Marca opcional de SIMPLE. Hasta 160 caracteres tras recortar los espacios exteriores.") JsonNode brand) {
    @JsonAnySetter public void rejectUnknown(String name,Object value){throw new IllegalArgumentException("Unknown property");}

    public String skuValue(Product.Type type) {
        if(sku==null || sku.isNull()) return null;
        if(sku.isTextual() || (type!=Product.Type.SIMPLE && (sku.isNumber() || sku.isBoolean()))) return sku.asText();
        throw new IllegalArgumentException("Invalid SKU");
    }

    public String brandValue() {
        if(brand==null || brand.isNull()) return null;
        if(brand.isTextual()) return brand.textValue();
        throw new IllegalArgumentException("Invalid brand");
    }
}
