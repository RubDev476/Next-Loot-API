package com.rubdev476.nextloot.shared.domain;

/**
 * Classifies uploaded images by domain purpose so storage adapters can organize assets
 * into dedicated folders and select context-appropriate fallback placeholders.
 */
public enum ImageCategory {

    /** User profile avatar picture. */
    AVATAR("avatars"),

    /** Marketplace hardware or gaming product listing photo. */
    PRODUCT("products");

    private final String subFolder;

    ImageCategory(String subFolder) {
        this.subFolder = subFolder;
    }

    /**
     * Returns the relative storage subfolder associated with this image category.
     *
     * @return subfolder name (e.g. {@code avatars} or {@code products}).
     */
    public String subFolder() {
        return subFolder;
    }
}
