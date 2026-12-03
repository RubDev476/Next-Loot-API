package com.rubdev476.nextloot.product.domain;

/**
 * Lifecycle availability states for a peer-to-peer marketplace product listing.
 * Constants match the PostgreSQL check constraint and frontend UI badges.
 */
public enum ProductAvailability {

    /** Listing is active and eligible for atomic P2P purchase. */
    DISPONIBLE,

    /** Listing has been sold or marked out of stock. */
    AGOTADO,

    /** Upcoming listing not yet available for purchase. */
    PROXIMAMENTE
}
