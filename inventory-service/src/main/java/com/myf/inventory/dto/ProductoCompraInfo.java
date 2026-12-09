package com.myf.inventory.dto;

import java.math.BigDecimal;
import java.util.List;

public record ProductoCompraInfo(
        Long id,
        String nombre,
        BigDecimal costoBotella,
        List<Presentacion> presentaciones
) {
    public record Presentacion(Long id, String tipo, BigDecimal volumenMl) {}
}
