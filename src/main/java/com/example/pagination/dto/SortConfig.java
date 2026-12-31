package com.example.pagination.dto;

import com.example.pagination.exception.BadRequestException;

public record SortConfig(SortField field, Direction direction) {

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
        Direction direction = switch (parts[1]) {
            case "asc" -> Direction.ASC;
            case "desc" -> Direction.DESC;
            default -> throw new BadRequestException("Unsupported sort direction");
        };
        return new SortConfig(field, direction);
    }

    public String directionSql() {
        return direction.name();
    }

    public String externalValue() {
        return field.externalName() + "," + direction.name().toLowerCase(java.util.Locale.ROOT);
    }

    public enum SortField {
        CREATED_AT("createdAt", "created_at"),
        PRICE("price", "price");

        private final String externalName;
        private final String sqlColumn;

        SortField(String externalName, String sqlColumn) {
            this.externalName = externalName;
            this.sqlColumn = sqlColumn;
        }

        public String externalName() {
            return externalName;
        }

        public String sqlColumn() {
            return sqlColumn;
        }
    }

    public enum Direction {
        ASC,
        DESC
    }
}
