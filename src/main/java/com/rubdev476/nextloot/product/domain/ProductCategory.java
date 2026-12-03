package com.rubdev476.nextloot.product.domain;

/**
 * Hardware and gaming product categories supported by NextLoot.
 * Constants match the PostgreSQL check constraint and the frontend catalog options.
 */
public enum ProductCategory {

    TARJETAS_GRAFICAS("TARJETAS GRAFICAS"),
    PROCESADORES_Y_CPUS("PROCESADORES Y CPUS"),
    PCS_GAMING_COMPLETAS("PCS GAMING COMPLETAS"),
    MONITORES_Y_PANTALLAS("MONITORES Y PANTALLAS"),
    PERIFERICOS_Y_ACCESORIOS("PERIFERICOS Y ACCESORIOS"),
    CONSOLAS_Y_VIDEOJUEGOS("CONSOLAS Y VIDEOJUEGOS"),
    COMPONENTES_Y_ALMACENAMIENTO("COMPONENTES Y ALMACENAMIENTO"),
    OTROS("OTROS");

    private final String displayLabel;

    ProductCategory(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    /**
     * Returns the Spanish display label matching the frontend filter dropdown.
     *
     * @return human-readable category label.
     */
    public String displayLabel() {
        return displayLabel;
    }
}
