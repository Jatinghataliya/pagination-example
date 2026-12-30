package com.example.pagination.dto;

import com.example.pagination.exception.BadRequestException;
import org.springframework.data.domain.Sort;

public record SortConfig(SortField field, Sort.Direction direction) {

    public static SortConfig parse(String value) {
        String normalized = value == null || value.isBlank() ? "createdAt,desc" : value.trim();
        String[] parts = normalized.split(",", -1);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new BadRequestException("sort must be one of createdAt,desc; createdAt,asc; price,asc; price,desc");
        }
        SortField field = switch (parts[0]) {
            case "createdAt" -> SortField.CREATED_AT;
            case "price" -> SortField.PRICE;
            default -> throw new BadRequestException("Unsupported sort field");
        };
        Sort.Direction direction = switch (parts[1]) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new BadRequestException("Unsupported sort direction");
        };
        return new SortConfig(field, direction);
    }

    public Sort toSpringSort() {
        return Sort.by(direction, field.property()).and(Sort.by(direction, "id"));
    }

    public String externalValue() {
        return field.externalName() + "," + direction.name().toLowerCase();
    }

    public enum SortField {
        CREATED_AT("createdAt", "createdAt"),
        PRICE("price", "price");

        private final String externalName;
        private final String property;

        SortField(String externalName, String property) {
            this.externalName = externalName;
            this.property = property;
        }

        public String externalName() {
            return externalName;
        }

        public String property() {
            return property;
        }
    }
}
