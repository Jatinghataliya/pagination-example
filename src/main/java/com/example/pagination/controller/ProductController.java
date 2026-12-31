package com.example.pagination.controller;

import com.example.pagination.dto.PaginatedResponse;
import com.example.pagination.dto.ProductFilter;
import com.example.pagination.dto.ProductItem;
import com.example.pagination.service.ProductPaginationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products", description = "Product search and pagination strategies")
public class ProductController {
    private final ProductPaginationService paginationService;

    public ProductController(ProductPaginationService paginationService) {
        this.paginationService = paginationService;
    }

    @GetMapping("/page")
    @Operation(
            summary = "Page-based product listing",
            description = "Uses a one-based page number and returns total item and page counts."
    )
    @ApiResponse(responseCode = "400", description = "Invalid filter, sort, page, or size")
    public PaginatedResponse<ProductItem> page(
            @ParameterObject @Valid @ModelAttribute ProductFilter filter,
            @Parameter(description = "Whitelisted field and direction", example = "createdAt,desc")
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @Parameter(description = "One-based page number", example = "1")
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @Parameter(description = "Number of products per page (1-100)", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return paginationService.page(filter, sort, page, size);
    }

    @GetMapping("/offset")
    @Operation(
            summary = "Offset-based product listing",
            description = "Uses a zero-based row offset and returns total item and page counts."
    )
    @ApiResponse(responseCode = "400", description = "Invalid filter, sort, offset, or limit")
    public PaginatedResponse<ProductItem> offset(
            @ParameterObject @Valid @ModelAttribute ProductFilter filter,
            @Parameter(description = "Whitelisted field and direction", example = "createdAt,desc")
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @Parameter(description = "Zero-based row offset", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) long offset,
            @Parameter(description = "Maximum number of products to return (1-100)", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return paginationService.offset(filter, sort, offset, limit);
    }

    @GetMapping("/keyset")
    @Operation(
            summary = "Keyset (seek)-based product listing",
            description = "Starts at the beginning when anchors are omitted. Continue forward by passing both "
                    + "afterId and afterSortValue from the previous response's nextUrl."
    )
    @ApiResponse(responseCode = "400", description = "Invalid filter, sort, anchor, or limit")
    public PaginatedResponse<ProductItem> keyset(
            @ParameterObject @Valid @ModelAttribute ProductFilter filter,
            @Parameter(description = "Whitelisted field and direction", example = "price,asc")
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @Parameter(description = "ID of the last product from the previous slice")
            @RequestParam(required = false) String afterId,
            @Parameter(description = "Sort value of the last product; an ISO-8601 Instant for createdAt, decimal for price")
            @RequestParam(required = false) String afterSortValue,
            @Parameter(description = "Maximum number of products to return (1-100)", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return paginationService.keyset(filter, sort, afterId, afterSortValue, limit);
    }

    @GetMapping("/cursor")
    @Operation(
            summary = "Bidirectional cursor product listing",
            description = "Omit cursor for the first slice. Follow nextUrl or prevUrl to navigate; a cursor is "
                    + "signed and bound to the active filters and sort."
    )
    @ApiResponse(responseCode = "400", description = "Invalid cursor, filter, sort, or limit")
    public PaginatedResponse<ProductItem> cursor(
            @ParameterObject @Valid @ModelAttribute ProductFilter filter,
            @Parameter(description = "Whitelisted field and direction", example = "price,asc")
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @Parameter(description = "Opaque signed cursor returned by a previous request")
            @RequestParam(required = false) String cursor,
            @Parameter(description = "Maximum number of products to return (1-100)", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return paginationService.cursor(filter, sort, cursor, limit);
    }
}
