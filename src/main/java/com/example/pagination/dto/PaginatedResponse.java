package com.example.pagination.dto;

import java.util.List;

public record PaginatedResponse<T>(List<T> data, PaginationMeta pagination) {
    public PaginatedResponse {
        data = List.copyOf(data);
    }
}
