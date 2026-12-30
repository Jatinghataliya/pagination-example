package com.example.pagination.repository;

import com.example.pagination.dto.CursorDirection;
import com.example.pagination.dto.ProductFilter;
import com.example.pagination.dto.SortConfig;
import com.example.pagination.entity.Product;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Repository
public class ProductQueryRepositoryImpl implements ProductQueryRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<Product> findOffset(ProductFilter filter, Sort sort, int offset, int limit) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Product> query = builder.createQuery(Product.class);
        Root<Product> root = query.from(Product.class);
        List<Predicate> predicates = basePredicates(filter, builder, root);
        List<jakarta.persistence.criteria.Order> orders = new ArrayList<>();
        for (Sort.Order order : sort) {
            Path<?> path = root.get(order.getProperty());
            orders.add(order.isAscending() ? builder.asc(path) : builder.desc(path));
        }
        query.select(root).where(builder.and(predicates.toArray(Predicate[]::new)))
                .orderBy(orders);
        return entityManager.createQuery(query).setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    @Override
    public List<Product> seek(ProductFilter filter, SortConfig sort, Object anchorValue, UUID anchorId,
                              CursorDirection direction, int limit) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Product> query = builder.createQuery(Product.class);
        Root<Product> root = query.from(Product.class);
        List<Predicate> predicates = basePredicates(filter, builder, root);
        if (anchorValue != null && anchorId != null) {
            predicates.add(seekPredicate(builder, root, sort, anchorValue, anchorId,
                    direction == CursorDirection.NEXT));
        }

        boolean reverseOrder = direction == CursorDirection.PREV;
        boolean ascending = sort.direction().isAscending() != reverseOrder;
        Path<UUID> idPath = root.get("id");
        if (sort.field() == SortConfig.SortField.CREATED_AT) {
            Path<Instant> sortPath = root.get("createdAt");
            query.orderBy(ascending ? builder.asc(sortPath) : builder.desc(sortPath),
                    ascending ? builder.asc(idPath) : builder.desc(idPath));
        } else {
            Path<BigDecimal> sortPath = root.get("price");
            query.orderBy(ascending ? builder.asc(sortPath) : builder.desc(sortPath),
                    ascending ? builder.asc(idPath) : builder.desc(idPath));
        }
        query.where(builder.and(predicates.toArray(Predicate[]::new)));
        TypedQuery<Product> typedQuery = entityManager.createQuery(query);
        typedQuery.setMaxResults(limit);
        return typedQuery.getResultList();
    }

    @Override
    public boolean existsOnSide(ProductFilter filter, SortConfig sort, Object anchorValue, UUID anchorId,
                                CursorDirection side) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Integer> query = builder.createQuery(Integer.class);
        Root<Product> root = query.from(Product.class);
        List<Predicate> predicates = basePredicates(filter, builder, root);
        predicates.add(seekPredicate(builder, root, sort, anchorValue, anchorId,
                side == CursorDirection.NEXT));
        query.select(builder.literal(1));
        query.where(builder.and(predicates.toArray(Predicate[]::new)));
        return !entityManager.createQuery(query).setMaxResults(1).getResultList().isEmpty();
    }

    private List<Predicate> basePredicates(ProductFilter filter, CriteriaBuilder builder, Root<Product> root) {
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(builder.isNull(root.get("deletedAt")));
        if (filter.category() != null) {
            predicates.add(builder.equal(builder.lower(root.get("category")), filter.category()));
        }
        if (filter.status() != null) {
            predicates.add(builder.equal(root.get("status"), filter.status()));
        }
        if (filter.minPrice() != null) {
            predicates.add(builder.greaterThanOrEqualTo(root.get("price"), filter.minPrice()));
        }
        if (filter.maxPrice() != null) {
            predicates.add(builder.lessThanOrEqualTo(root.get("price"), filter.maxPrice()));
        }
        return predicates;
    }

    private Predicate seekPredicate(CriteriaBuilder builder, Root<Product> root, SortConfig sort,
                                   Object anchorValue, UUID anchorId, boolean after) {
        boolean greater = sort.direction().isAscending() == after;
        Predicate sortComparison;
        Predicate sortEquals;
        if (sort.field() == SortConfig.SortField.CREATED_AT) {
            Path<Instant> sortPath = root.get("createdAt");
            Instant value = (Instant) anchorValue;
            sortComparison = greater ? builder.greaterThan(sortPath, value) : builder.lessThan(sortPath, value);
            sortEquals = builder.equal(sortPath, value);
        } else {
            Path<BigDecimal> sortPath = root.get("price");
            BigDecimal value = (BigDecimal) anchorValue;
            sortComparison = greater ? builder.greaterThan(sortPath, value) : builder.lessThan(sortPath, value);
            sortEquals = builder.equal(sortPath, value);
        }
        Path<UUID> idPath = root.get("id");
        Predicate idComparison = greater ? builder.greaterThan(idPath, anchorId) : builder.lessThan(idPath, anchorId);
        return builder.or(sortComparison, builder.and(sortEquals, idComparison));
    }
}
