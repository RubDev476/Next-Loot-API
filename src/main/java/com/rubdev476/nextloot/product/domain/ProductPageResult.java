package com.rubdev476.nextloot.product.domain;

import java.util.List;

/**
 * Pure Java immutable pagination result (Java {@code record}) decoupling {@code product/domain}
 * from Spring Data's {@code Page} interface (Hexagonal Architecture).
 *
 * @param content       products in the current page.
 * @param page          zero-based current page index.
 * @param size          requested page size.
 * @param totalElements total matching products across all pages.
 * @param totalPages    total available pages.
 * @param first         {@code true} when this is the first page.
 * @param last          {@code true} when this is the last page.
 */
public record ProductPageResult(
        List<Product> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {

    /**
     * Compact constructor ensuring an unmodifiable product list.
     */
    public ProductPageResult {
        content = content == null ? List.of() : List.copyOf(content);
    }
}
