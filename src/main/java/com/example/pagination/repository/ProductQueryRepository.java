package com.example.pagination.repository;

import com.example.pagination.dto.CursorDirection;
import com.example.pagination.dto.ProductFilter;
import com.example.pagination.dto.SortConfig;
import com.example.pagination.entity.Product;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.UUID;

public interface ProductQueryRepository {
    List<Product> seek(ProductFilter filter, SortConfig sort, Object anchorValue, UUID anchorId,
                       CursorDirection direction, int limit);

    List<Product> findOffset(ProductFilter filter, Sort sort, int offset, int limit);

    boolean existsOnSide(ProductFilter filter, SortConfig sort, Object anchorValue, UUID anchorId,
                         CursorDirection side);
}
