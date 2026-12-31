package com.example.pagination.dto;

import com.example.pagination.model.ProductStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.Locale;

public record ProductFilter(
        @Schema(description = "Exact category match, case-insensitive", example = "electronics")
        String category,
        @Schema(description = "Product status", example = "ACTIVE")
        ProductStatus status,
        @Schema(description = "Inclusive minimum price", example = "10.00")
        BigDecimal minPrice,
        @Schema(description = "Inclusive maximum price", example = "250.00")
        BigDecimal maxPrice
) {

    public ProductFilter {
        if (category != null) {
            category = category.trim().toLowerCase(Locale.ROOT);
            if (category.isEmpty()) {
                category = null;
            }
        }
        if (minPrice != null) {
            minPrice = minPrice.stripTrailingZeros();
        }
        if (maxPrice != null) {
            maxPrice = maxPrice.stripTrailingZeros();
        }
    }
}
