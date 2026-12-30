package com.example.pagination.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaginationMeta(
        String strategy,
        int limit,
        boolean hasNext,
        boolean hasPrev,
        String nextCursor,
        String prevCursor,
        Long totalItems,
        Integer totalPages,
        String nextUrl,
        String prevUrl
) {
}
