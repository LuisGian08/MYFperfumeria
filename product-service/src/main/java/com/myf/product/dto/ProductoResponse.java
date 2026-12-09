package com.myf.product.dto;

import java.math.BigDecimal;
import java.math.BigDecimal;
import java.util.List;

public record ProductoResponse(Long id, Long categoriaId, String categoria, Long marcaId, String marca,
        String codigo, String nombre, String descripcion, String notasSalida, String notasCorazon,
        String notasFondo, String genero, String imagenUrl, BigDecimal costoBotella, String estado,
        List<PresentacionResponse> presentaciones) {
    public record PresentacionResponse(Long id, String tipo, BigDecimal volumenMl, BigDecimal precio, String estado) {}
}
