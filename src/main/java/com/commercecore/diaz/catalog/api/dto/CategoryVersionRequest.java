package com.commercecore.diaz.catalog.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record CategoryVersionRequest(@NotNull @PositiveOrZero Long version) { }
