package com.example.pagination.dto;

import com.example.pagination.entity.Product;
import com.example.pagination.model.ProductStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProductItem(
        UUID id,
        String name,
        String category,
        BigDecimal price,
        ProductStatus status,
        Instant createdAt
) {
    public static ProductItem from(Product product) {
        return new ProductItem(
                product.getId(),
                product.getName(),
                product.getCategory(),
                product.getPrice(),
                product.getStatus(),
                product.getCreatedAt()
        );
    }
}
