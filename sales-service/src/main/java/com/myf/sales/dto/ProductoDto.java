package com.myf.sales.dto;
import java.math.BigDecimal;
import java.util.List;
public record ProductoDto(Long id, Long categoriaId, String categoria, Long marcaId, String marca,
        String codigo, String nombre, String descripcion, String notasSalida, String notasCorazon,
        String notasFondo, String genero, String imagenUrl, String estado, List<PresentacionDto> presentaciones) {
    public record PresentacionDto(Long id, String tipo, BigDecimal volumenMl, BigDecimal precio, String estado) {}
}
