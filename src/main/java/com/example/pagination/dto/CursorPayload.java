package com.example.pagination.dto;

import java.util.UUID;

public record CursorPayload(
        String sortField,
        String anchorSortValue,
        UUID anchorId,
        String baseDirection,
        CursorDirection cursorDirection,
        String filterHash
) {
}
