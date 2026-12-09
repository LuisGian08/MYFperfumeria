package com.myf.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record PedidoCompraResponse(
        Long id,
        LocalDateTime fechaPedido,
        BigDecimal costoEnvio,
        BigDecimal totalCosto,
        BigDecimal mermaPorcentaje,
        String observacion,
        List<Item> items
) {
    public record Item(
            String tipo,
            Long productoId,
            String nombreProducto,
            Long presentacionId,
            BigDecimal volumenMl,
            Integer cantidad,
            BigDecimal costoUnitario,
            BigDecimal costoEnvioAsignado,
            BigDecimal costoTotal,
            BigDecimal costoEstimadoDecant5,
            BigDecimal costoEstimadoDecant10
    ) {}
}
