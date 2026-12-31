package com.example.pagination.entity;

import com.example.pagination.model.ProductStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Product(
        UUID id,
        String name,
        String category,
        BigDecimal price,
        ProductStatus status,
        Instant createdAt,
        Instant deletedAt
) {
}
