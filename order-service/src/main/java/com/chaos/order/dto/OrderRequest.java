package com.chaos.order.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record OrderRequest(
    @NotNull Long userId,
    @NotBlank String product,
    @Min(1) Integer quantity,
    @Positive BigDecimal price
) {}
