package com.example.pagination.dto;

import com.example.pagination.model.ProductStatus;

import java.math.BigDecimal;
import java.util.Locale;

public record ProductFilter(String category, ProductStatus status, BigDecimal minPrice, BigDecimal maxPrice) {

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
