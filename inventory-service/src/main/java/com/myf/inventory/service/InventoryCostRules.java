package com.myf.inventory.service;

import java.math.BigDecimal;

public final class InventoryCostRules {
    public static final String FRASCO_5ML = "FRASCO_5ML";
    public static final String FRASCO_10ML = "FRASCO_10ML";
    public static final BigDecimal COSTO_ETIQUETA = new BigDecimal("0.50");
    public static final BigDecimal COSTO_FRASCO_5ML = new BigDecimal("1.50").add(COSTO_ETIQUETA);
    public static final BigDecimal COSTO_FRASCO_10ML = new BigDecimal("2.00").add(COSTO_ETIQUETA);
    public static final BigDecimal MERMA_PORCENTAJE = new BigDecimal("5.00");
    public static final BigDecimal RENDIMIENTO = new BigDecimal("0.95");

    private InventoryCostRules() {}

    public static BigDecimal costoAtomizador(String tipo) {
        return switch (tipo) {
            case FRASCO_5ML -> COSTO_FRASCO_5ML;
            case FRASCO_10ML -> COSTO_FRASCO_10ML;
            default -> throw new IllegalArgumentException("Tipo de frasco no válido");
        };
    }
}
