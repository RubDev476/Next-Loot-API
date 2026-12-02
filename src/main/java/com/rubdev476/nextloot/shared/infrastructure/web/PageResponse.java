package com.rubdev476.nextloot.shared.infrastructure.web;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Immutable DTO (Java {@code record}) implementing the Adapter/Wrapper pattern around
 * Spring Data's {@link Page}. Provides a stable, minimal pagination JSON contract so
 * internal Spring Data pagination fields are never leaked to API consumers.
 *
 * @param <T>           element type contained in the current page.
 * @param content       items belonging to the current page.
 * @param page          zero-based current page index.
 * @param size          requested maximum page size.
 * @param totalElements total number of matching elements across all pages.
 * @param totalPages    total number of available pages.
 * @param first         {@code true} if this is the first page.
 * @param last          {@code true} if this is the last page.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {

    /**
     * Static factory method adapting a Spring Data {@link Page} into an immutable {@link PageResponse}.
     *
     * @param springPage Spring Data page returned by a persistence adapter.
     * @param <T>        element type.
     * @return stable {@link PageResponse} DTO ready for JSON serialization.
     */
    public static <T> PageResponse<T> from(Page<T> springPage) {
        return new PageResponse<>(
                List.copyOf(springPage.getContent()),
                springPage.getNumber(),
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages(),
                springPage.isFirst(),
                springPage.isLast()
        );
    }
}
