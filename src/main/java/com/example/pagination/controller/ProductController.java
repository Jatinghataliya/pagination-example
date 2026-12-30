package com.example.pagination.controller;

import com.example.pagination.dto.PaginatedResponse;
import com.example.pagination.dto.ProductFilter;
import com.example.pagination.dto.ProductItem;
import com.example.pagination.service.ProductPaginationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/products")
public class ProductController {
    private final ProductPaginationService paginationService;

    public ProductController(ProductPaginationService paginationService) {
        this.paginationService = paginationService;
    }

    @GetMapping("/page")
    public PaginatedResponse<ProductItem> page(
            @Valid @ModelAttribute ProductFilter filter,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return paginationService.page(filter, sort, page, size);
    }

    @GetMapping("/offset")
    public PaginatedResponse<ProductItem> offset(
            @Valid @ModelAttribute ProductFilter filter,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(defaultValue = "0") @Min(0) long offset,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return paginationService.offset(filter, sort, offset, limit);
    }

    @GetMapping("/keyset")
    public PaginatedResponse<ProductItem> keyset(
            @Valid @ModelAttribute ProductFilter filter,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(required = false) String afterId,
            @RequestParam(required = false) String afterSortValue,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return paginationService.keyset(filter, sort, afterId, afterSortValue, limit);
    }

    @GetMapping("/cursor")
    public PaginatedResponse<ProductItem> cursor(
            @Valid @ModelAttribute ProductFilter filter,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return paginationService.cursor(filter, sort, cursor, limit);
    }
}
