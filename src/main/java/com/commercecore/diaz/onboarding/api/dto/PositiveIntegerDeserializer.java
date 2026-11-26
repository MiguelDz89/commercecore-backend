package com.commercecore.diaz.onboarding.api.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import java.io.IOException;

public class PositiveIntegerDeserializer extends JsonDeserializer<Integer> {
    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return context.reportInputMismatch(Integer.class, "Expected a positive integer");
        }
        int value = parser.getIntValue();
        if (value < 1) {
            return context.reportInputMismatch(Integer.class, "Expected a positive integer");
        }
        return value;
    }

    @Override
    public Integer getNullValue(DeserializationContext context) throws JsonMappingException {
        return context.reportInputMismatch(Integer.class, "Expected a positive integer");
    }

    @Override
    public Integer getAbsentValue(DeserializationContext context) {
        return null;
    }
}
