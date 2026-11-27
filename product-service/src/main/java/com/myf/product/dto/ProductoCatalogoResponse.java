package com.myf.product.dto;

import java.math.BigDecimal;
import java.util.List;

public record ProductoCatalogoResponse(Long id, String codigo, String categoria, String marca, String nombre, String genero,
        String descripcion, String notasSalida, String notasCorazon, String notasFondo,
        String imagenUrl, List<Presentacion> presentaciones) {
    public record Presentacion(Long id, String tipo, BigDecimal volumenMl, BigDecimal precio) {}
}
