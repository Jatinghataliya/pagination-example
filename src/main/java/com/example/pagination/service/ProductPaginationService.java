package com.example.pagination.service;

import com.example.pagination.dto.CursorDirection;
import com.example.pagination.dto.CursorPayload;
import com.example.pagination.dto.PaginatedResponse;
import com.example.pagination.dto.PaginationMeta;
import com.example.pagination.dto.ProductFilter;
import com.example.pagination.dto.ProductItem;
import com.example.pagination.dto.SortConfig;
import com.example.pagination.entity.Product;
import com.example.pagination.exception.BadRequestException;
import com.example.pagination.exception.InvalidCursorException;
import com.example.pagination.repository.ProductRepository;
import com.example.pagination.repository.ProductSpecifications;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class ProductPaginationService {
    private static final int MAX_LIMIT = 100;
    private static final String PRODUCTS_PATH = "/api/v1/products";

    private final ProductRepository repository;
    private final CursorCodec cursorCodec;
    private final ObjectMapper objectMapper;

    public ProductPaginationService(ProductRepository repository, CursorCodec cursorCodec, ObjectMapper objectMapper) {
        this.repository = repository;
        this.cursorCodec = cursorCodec;
        this.objectMapper = objectMapper;
    }

    public PaginatedResponse<ProductItem> page(ProductFilter filter, String sortValue, int page, int size) {
        validateFilter(filter);
        SortConfig sort = SortConfig.parse(sortValue);
        Page<Product> result = repository.findAll(ProductSpecifications.forFilter(filter),
                PageRequest.of(page - 1, size, sort.toSpringSort()));
        boolean hasPrev = page > 1 && result.getTotalElements() > 0;
        boolean hasNext = result.hasNext();
        String nextUrl = hasNext ? pageUrl(filter, sort, page + 1, size) : null;
        String prevUrl = hasPrev ? pageUrl(filter, sort, page - 1, size) : null;
        PaginationMeta meta = new PaginationMeta("PAGE", size, hasNext, hasPrev, null, null,
                result.getTotalElements(), result.getTotalPages(), nextUrl, prevUrl);
        return response(result.getContent(), meta);
    }

    public PaginatedResponse<ProductItem> offset(ProductFilter filter, String sortValue, long offset, int limit) {
        validateFilter(filter);
        SortConfig sort = SortConfig.parse(sortValue);
        if (offset > Integer.MAX_VALUE) {
            throw new BadRequestException("offset must not exceed 2147483647");
        }
        long total = repository.count(ProductSpecifications.forFilter(filter));
        List<Product> products = repository.findOffset(filter, sort.toSpringSort(), (int) offset, limit);
        boolean hasPrev = offset > 0 && total > 0;
        boolean hasNext = offset + products.size() < total;
        long nextOffset = offset + limit;
        long previousOffset = Math.max(0, offset - limit);
        String nextUrl = hasNext ? offsetUrl(filter, sort, nextOffset, limit) : null;
        String prevUrl = hasPrev ? offsetUrl(filter, sort, previousOffset, limit) : null;
        int totalPages = (int) ((total + limit - 1) / limit);
        PaginationMeta meta = new PaginationMeta("OFFSET", limit, hasNext, hasPrev, null, null,
                total, totalPages, nextUrl, prevUrl);
        return response(products, meta);
    }

    public PaginatedResponse<ProductItem> keyset(ProductFilter filter, String sortValue, String afterId,
                                                  String afterSortValue, int limit) {
        validateFilter(filter);
        SortConfig sort = SortConfig.parse(sortValue);
        UUID anchorId = parseUuid(afterId);
        Object anchorValue = parseSortValue(sort, afterSortValue);
        if ((anchorId == null) != (anchorValue == null)) {
            throw new BadRequestException("afterId and afterSortValue must be provided together");
        }
        List<Product> fetched = repository.seek(filter, sort, anchorValue, anchorId, CursorDirection.NEXT, limit + 1);
        boolean hasNext = fetched.size() > limit;
        List<Product> products = hasNext ? fetched.subList(0, limit) : fetched;
        boolean hasPrev = !products.isEmpty() && repository.existsOnSide(filter, sort,
                sortValue(products.get(0), sort), products.get(0).getId(), CursorDirection.PREV);
        String nextUrl = hasNext && !products.isEmpty()
                ? keysetUrl(filter, sort, products.get(products.size() - 1), limit)
                : null;
        return response(products, new PaginationMeta("KEYSET", limit, hasNext, hasPrev, null, null,
                null, null, nextUrl, null));
    }

    public PaginatedResponse<ProductItem> cursor(ProductFilter filter, String sortValue, String cursor, int limit) {
        validateFilter(filter);
        SortConfig sort = SortConfig.parse(sortValue);
        String filterHash = filterHash(filter, sort);
        CursorPayload payload = cursor == null ? null : cursorCodec.decode(cursor);
        CursorDirection travel = payload == null ? CursorDirection.NEXT : payload.cursorDirection();
        Object anchorValue = null;
        UUID anchorId = null;
        if (payload != null) {
            validateCursor(payload, sort, filterHash);
            anchorValue = parseSortValue(sort, payload.anchorSortValue());
            anchorId = payload.anchorId();
        }

        List<Product> fetched = repository.seek(filter, sort, anchorValue, anchorId, travel, limit + 1);
        boolean moreInTravelDirection = fetched.size() > limit;
        List<Product> products = moreInTravelDirection
                ? new java.util.ArrayList<>(fetched.subList(0, limit))
                : new java.util.ArrayList<>(fetched);
        if (travel == CursorDirection.PREV) {
            java.util.Collections.reverse(products);
        }

        boolean hasNext;
        boolean hasPrev;
        if (travel == CursorDirection.NEXT) {
            hasNext = moreInTravelDirection;
            hasPrev = !products.isEmpty()
                    ? repository.existsOnSide(filter, sort, sortValue(products.get(0), sort),
                    products.get(0).getId(), CursorDirection.PREV)
                    : payload != null && repository.existsOnSide(filter, sort, anchorValue, anchorId,
                    CursorDirection.PREV);
        } else {
            hasPrev = moreInTravelDirection;
            hasNext = !products.isEmpty()
                    ? repository.existsOnSide(filter, sort, sortValue(products.get(products.size() - 1), sort),
                    products.get(products.size() - 1).getId(), CursorDirection.NEXT)
                    : payload != null && repository.existsOnSide(filter, sort, anchorValue, anchorId,
                    CursorDirection.NEXT);
        }

        String nextCursor = hasNext && !products.isEmpty()
                ? encodeCursor(products.get(products.size() - 1), sort, CursorDirection.NEXT, filterHash)
                : null;
        String prevCursor = hasPrev && !products.isEmpty()
                ? encodeCursor(products.get(0), sort, CursorDirection.PREV, filterHash)
                : null;
        String nextUrl = nextCursor == null ? null : cursorUrl(filter, sort, limit, nextCursor);
        String prevUrl = prevCursor == null ? null : cursorUrl(filter, sort, limit, prevCursor);
        return response(products, new PaginationMeta("CURSOR", limit, hasNext, hasPrev,
                nextCursor, prevCursor, null, null, nextUrl, prevUrl));
    }

    private void validateFilter(ProductFilter filter) {
        if (filter.minPrice() != null && filter.maxPrice() != null
                && filter.minPrice().compareTo(filter.maxPrice()) > 0) {
            throw new BadRequestException("minPrice must be less than or equal to maxPrice");
        }
    }

    private UUID parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException("afterId must be a UUID");
        }
    }

    private Object parseSortValue(SortConfig sort, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return sort.field() == SortConfig.SortField.CREATED_AT
                    ? Instant.parse(value)
                    : new BigDecimal(value);
        } catch (DateTimeParseException | NumberFormatException exception) {
            throw new BadRequestException("afterSortValue is invalid for the selected sort field");
        }
    }

    private void validateCursor(CursorPayload payload, SortConfig sort, String filterHash) {
        if (!payload.sortField().equals(sort.field().externalName())
                || !payload.baseDirection().equals(sort.direction().name())
                || !MessageDigest.isEqual(payload.filterHash().getBytes(StandardCharsets.US_ASCII),
                filterHash.getBytes(StandardCharsets.US_ASCII))) {
            throw new InvalidCursorException();
        }
        try {
            parseSortValue(sort, payload.anchorSortValue());
        } catch (BadRequestException exception) {
            throw new InvalidCursorException();
        }
    }

    private String encodeCursor(Product product, SortConfig sort, CursorDirection direction, String filterHash) {
        return cursorCodec.encode(new CursorPayload(sort.field().externalName(),
                sortValue(product, sort).toString(), product.getId(), sort.direction().name(), direction, filterHash));
    }

    private Object sortValue(Product product, SortConfig sort) {
        return sort.field() == SortConfig.SortField.CREATED_AT ? product.getCreatedAt() : product.getPrice();
    }

    private String filterHash(ProductFilter filter, SortConfig sort) {
        try {
            String canonical = objectMapper.writeValueAsString(List.of(
                    filter.category() == null ? "" : filter.category(),
                    filter.status() == null ? "" : filter.status().name(),
                    filter.minPrice() == null ? "" : filter.minPrice().toPlainString(),
                    filter.maxPrice() == null ? "" : filter.maxPrice().toPlainString(),
                    sort.field().externalName(),
                    sort.direction().name()
            ));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (JsonProcessingException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Could not hash cursor filters", exception);
        }
    }

    private PaginatedResponse<ProductItem> response(List<Product> products, PaginationMeta meta) {
        return new PaginatedResponse<>(products.stream().map(ProductItem::from).toList(), meta);
    }

    private String pageUrl(ProductFilter filter, SortConfig sort, int page, int size) {
        UriComponentsBuilder builder = baseUrl("/page", filter, sort)
                .queryParam("page", page).queryParam("size", size);
        return builder.build().encode().toUriString();
    }

    private String offsetUrl(ProductFilter filter, SortConfig sort, long offset, int limit) {
        return baseUrl("/offset", filter, sort).queryParam("offset", offset).queryParam("limit", limit)
                .build().encode().toUriString();
    }

    private String keysetUrl(ProductFilter filter, SortConfig sort, Product anchor, int limit) {
        return baseUrl("/keyset", filter, sort).queryParam("afterId", anchor.getId())
                .queryParam("afterSortValue", sortValue(anchor, sort)).queryParam("limit", limit)
                .build().encode().toUriString();
    }

    private String cursorUrl(ProductFilter filter, SortConfig sort, int limit, String cursor) {
        return baseUrl("/cursor", filter, sort).queryParam("limit", limit).queryParam("cursor", cursor)
                .build().encode().toUriString();
    }

    private UriComponentsBuilder baseUrl(String endpoint, ProductFilter filter, SortConfig sort) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(PRODUCTS_PATH + endpoint)
                .queryParam("sort", sort.externalValue());
        if (filter.category() != null) {
            builder.queryParam("category", filter.category());
        }
        if (filter.status() != null) {
            builder.queryParam("status", filter.status());
        }
        if (filter.minPrice() != null) {
            builder.queryParam("minPrice", filter.minPrice().toPlainString());
        }
        if (filter.maxPrice() != null) {
            builder.queryParam("maxPrice", filter.maxPrice().toPlainString());
        }
        return builder;
    }
}
