package com.myf.report.dto;

import java.math.BigDecimal;

public record ReporteProductoAgrupado(
        Long productoId,
        String nombreProducto,
        Long cantidadVendida,
        BigDecimal totalVendido) {
}
