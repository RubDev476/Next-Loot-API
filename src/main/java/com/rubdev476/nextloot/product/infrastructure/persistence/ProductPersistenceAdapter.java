package com.rubdev476.nextloot.product.infrastructure.persistence;

import com.rubdev476.nextloot.product.domain.Money;
import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductPageResult;
import com.rubdev476.nextloot.product.domain.ProductRepositoryPort;
import com.rubdev476.nextloot.product.domain.ProductSearchCriteria;
import com.rubdev476.nextloot.shared.domain.BadRequestException;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence Adapter (Hexagonal Architecture — Adapter pattern) implementing
 * {@link ProductRepositoryPort} via {@link SpringDataProductRepository}.
 * Builds safe parameterized JPA {@link Specification} predicates and strictly whitelisted
 * {@link Sort} orders so user-supplied sort strings can never trigger JPQL/SQL injection.
 */
@Repository
public class ProductPersistenceAdapter implements ProductRepositoryPort {

    private final SpringDataProductRepository jpaRepository;

    /**
     * Creates the adapter with constructor-injected Spring Data repository.
     *
     * @param jpaRepository Spring Data JPA product repository.
     */
    public ProductPersistenceAdapter(SpringDataProductRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<Product> findActiveById(UUID id) {
        return jpaRepository.findByIdAndDeletedAtIsNull(id).map(this::toDomain);
    }

    @Override
    public Optional<Product> findActiveByIdForUpdate(UUID id) {
        return jpaRepository.findActiveByIdForUpdate(id).map(this::toDomain);
    }

    @Override
    public ProductPageResult searchActive(ProductSearchCriteria criteria) {
        Specification<ProductJpaEntity> spec = buildSpecification(criteria);
        Pageable pageable = PageRequest.of(criteria.page(), criteria.size(), resolveSort(criteria.sort()));
        Page<ProductJpaEntity> page = jpaRepository.findAll(spec, pageable);

        List<Product> domainItems = page.getContent().stream()
                .map(this::toDomain)
                .toList();

        return new ProductPageResult(
                domainItems,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }

    @Override
    public List<Product> findActiveBySellerId(UUID sellerId, boolean includeUnavailable) {
        List<ProductJpaEntity> entities = includeUnavailable
                ? jpaRepository.findBySellerIdAndDeletedAtIsNullOrderByCreatedAtDesc(sellerId)
                : jpaRepository.findBySellerIdAndAvailabilityAndDeletedAtIsNullOrderByCreatedAtDesc(
                        sellerId,
                        ProductAvailability.DISPONIBLE
                );
        return entities.stream().map(this::toDomain).toList();
    }

    /**
     * Persists a new or modified {@link Product} aggregate. Reuses the managed JPA entity
     * on updates so Hibernate's {@code @Version} optimistic-lock tracking works seamlessly.
     *
     * @param product domain aggregate to persist.
     * @return persisted domain aggregate reflecting the updated optimistic-lock version.
     */
    @Override
    public Product save(Product product) {
        ProductJpaEntity entity = jpaRepository.findById(product.getId())
                .orElseGet(ProductJpaEntity::new);

        applyToEntity(product, entity);
        ProductJpaEntity saved = jpaRepository.saveAndFlush(entity);
        return toDomain(saved);
    }

    /**
     * Builds parameterized JPA Criteria predicates over active ({@code deleted_at IS NULL})
     * and {@link ProductAvailability#DISPONIBLE} public catalog products.
     *
     * @param criteria validated catalog search criteria.
     * @return composed {@link Specification}.
     */
    private Specification<ProductJpaEntity> buildSpecification(ProductSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));
            predicates.add(cb.equal(root.get("availability"), ProductAvailability.DISPONIBLE));

            if (criteria.query() != null) {
                String pattern = "%" + criteria.query().toLowerCase() + "%";
                Predicate matchName = cb.like(cb.lower(root.get("name")), pattern);
                Predicate matchDesc = cb.like(cb.lower(root.get("description")), pattern);
                Predicate matchLoc = cb.like(cb.lower(root.get("location")), pattern);
                predicates.add(cb.or(matchName, matchDesc, matchLoc));
            }
            if (criteria.category() != null) {
                predicates.add(cb.equal(root.get("category"), criteria.category()));
            }
            if (criteria.minPrice() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), criteria.minPrice()));
            }
            if (criteria.maxPrice() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), criteria.maxPrice()));
            }
            if (criteria.sellerId() != null) {
                predicates.add(cb.equal(root.get("sellerId"), criteria.sellerId()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * Maps whitelisted sort aliases to Spring Data {@link Sort} instances.
     *
     * @param sortParam normalized sort token.
     * @return safe {@link Sort} specification.
     */
    private Sort resolveSort(String sortParam) {
        return switch (sortParam) {
            case "newest" -> Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));
            case "oldest" -> Sort.by(Sort.Direction.ASC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));
            case "price_asc" -> Sort.by(Sort.Direction.ASC, "price").and(Sort.by(Sort.Direction.DESC, "createdAt"));
            case "price_desc" -> Sort.by(Sort.Direction.DESC, "price").and(Sort.by(Sort.Direction.DESC, "createdAt"));
            default -> throw new BadRequestException(
                    "Parámetro de ordenamiento inválido. Valores permitidos: newest, oldest, price_asc, price_desc"
            );
        };
    }

    private Product toDomain(ProductJpaEntity entity) {
        return Product.reconstitute(
                entity.getId(),
                entity.getSellerId(),
                entity.getBuyerId(),
                entity.getName(),
                entity.getDescription(),
                Money.of(entity.getPrice()),
                entity.getLocation(),
                entity.getImageUrl(),
                entity.getCategory(),
                entity.getAvailability(),
                entity.getVersion(),
                entity.getDeletedAt(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private void applyToEntity(Product product, ProductJpaEntity entity) {
        entity.setId(product.getId());
        entity.setSellerId(product.getSellerId());
        entity.setBuyerId(product.getBuyerId());
        entity.setName(product.getName());
        entity.setDescription(product.getDescription());
        entity.setPrice(product.getPrice().amount());
        entity.setLocation(product.getLocation());
        entity.setImageUrl(product.getImageUrl());
        entity.setCategory(product.getCategory());
        entity.setAvailability(product.getAvailability());
        entity.setDeletedAt(product.getDeletedAt());
        entity.setCreatedAt(product.getCreatedAt());
        entity.setUpdatedAt(product.getUpdatedAt());
    }
}
