package com.example.pagination.repository;

import com.example.pagination.dto.CursorDirection;
import com.example.pagination.dto.ProductFilter;
import com.example.pagination.dto.SortConfig;
import com.example.pagination.entity.Product;
import com.example.pagination.model.ProductStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Repository
public class ProductRepository {
    private static final String PRODUCT_COLUMNS =
            "id, name, category, price, status, created_at, deleted_at";

    private static final RowMapper<Product> PRODUCT_ROW_MAPPER = (resultSet, rowNumber) -> {
        Timestamp deletedAt = resultSet.getTimestamp("deleted_at");
        return new Product(
                resultSet.getObject("id", UUID.class),
                resultSet.getString("name"),
                resultSet.getString("category"),
                resultSet.getBigDecimal("price"),
                ProductStatus.valueOf(resultSet.getString("status")),
                resultSet.getTimestamp("created_at").toInstant(),
                deletedAt == null ? null : deletedAt.toInstant()
        );
    };

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public ProductRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Product> findPage(ProductFilter filter, SortConfig sort, long offset, int limit) {
        return findLimited(filter, sort, offset, limit);
    }

    public List<Product> findOffset(ProductFilter filter, SortConfig sort, int offset, int limit) {
        return findLimited(filter, sort, offset, limit);
    }

    public long count(ProductFilter filter) {
        FilteredQuery query = filteredQuery(filter);
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE " + query.where(),
                query.parameters(),
                Long.class
        );
        return count == null ? 0 : count;
    }

    public List<Product> seek(ProductFilter filter, SortConfig sort, Object anchorValue, UUID anchorId,
                              CursorDirection direction, int limit) {
        FilteredQuery query = filteredQuery(filter);
        StringBuilder sql = new StringBuilder("SELECT ")
                .append(PRODUCT_COLUMNS)
                .append(" FROM products WHERE ")
                .append(query.where());
        MapSqlParameterSource parameters = query.parameters().addValue("limit", limit);

        if (anchorValue != null && anchorId != null) {
            sql.append(" AND ").append(seekCondition(sort, direction == CursorDirection.NEXT));
            parameters.addValue("anchorValue", sqlAnchorValue(sort, anchorValue))
                    .addValue("anchorId", anchorId);
        }

        boolean ascending = sort.direction() == SortConfig.Direction.ASC;
        if (direction == CursorDirection.PREV) {
            ascending = !ascending;
        }
        String orderDirection = ascending ? "ASC" : "DESC";
        sql.append(" ORDER BY ")
                .append(sort.field().sqlColumn()).append(' ').append(orderDirection)
                .append(", id ").append(orderDirection)
                .append(" LIMIT :limit");

        return jdbcTemplate.query(sql.toString(), parameters, PRODUCT_ROW_MAPPER);
    }

    public boolean existsOnSide(ProductFilter filter, SortConfig sort, Object anchorValue, UUID anchorId,
                                CursorDirection side) {
        FilteredQuery query = filteredQuery(filter);
        String sql = "SELECT 1 FROM products WHERE " + query.where()
                + " AND " + seekCondition(sort, side == CursorDirection.NEXT)
                + " LIMIT 1";
        MapSqlParameterSource parameters = query.parameters()
                .addValue("anchorValue", sqlAnchorValue(sort, anchorValue))
                .addValue("anchorId", anchorId);
        return !jdbcTemplate.query(sql, parameters, (resultSet, rowNumber) -> 1).isEmpty();
    }

    private List<Product> findLimited(ProductFilter filter, SortConfig sort, long offset, int limit) {
        FilteredQuery query = filteredQuery(filter);
        String direction = sort.directionSql();
        String sql = "SELECT " + PRODUCT_COLUMNS + " FROM products WHERE " + query.where()
                + " ORDER BY " + sort.field().sqlColumn() + " " + direction
                + ", id " + direction
                + " LIMIT :limit OFFSET :offset";
        MapSqlParameterSource parameters = query.parameters()
                .addValue("limit", limit)
                .addValue("offset", offset);
        return jdbcTemplate.query(sql, parameters, PRODUCT_ROW_MAPPER);
    }

    private FilteredQuery filteredQuery(ProductFilter filter) {
        List<String> conditions = new ArrayList<>();
        conditions.add("deleted_at IS NULL");
        MapSqlParameterSource parameters = new MapSqlParameterSource();

        if (filter.category() != null) {
            conditions.add("LOWER(category) = :category");
            parameters.addValue("category", filter.category());
        }
        if (filter.status() != null) {
            conditions.add("status = :status");
            parameters.addValue("status", filter.status().name());
        }
        if (filter.minPrice() != null) {
            conditions.add("price >= :minPrice");
            parameters.addValue("minPrice", filter.minPrice());
        }
        if (filter.maxPrice() != null) {
            conditions.add("price <= :maxPrice");
            parameters.addValue("maxPrice", filter.maxPrice());
        }
        return new FilteredQuery(String.join(" AND ", conditions), parameters);
    }

    private String seekCondition(SortConfig sort, boolean after) {
        boolean greater = (sort.direction() == SortConfig.Direction.ASC) == after;
        String operator = greater ? ">" : "<";
        String column = sort.field().sqlColumn();
        return "(" + column + " " + operator + " :anchorValue"
                + " OR (" + column + " = :anchorValue AND id " + operator + " :anchorId))";
    }

    private Object sqlAnchorValue(SortConfig sort, Object anchorValue) {
        if (sort.field() == SortConfig.SortField.CREATED_AT) {
            return Timestamp.from((Instant) anchorValue);
        }
        return (BigDecimal) anchorValue;
    }

    private record FilteredQuery(String where, MapSqlParameterSource parameters) {
    }
}
