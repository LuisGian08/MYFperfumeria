package com.myf.sales.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record VentaRequest(
        @Schema(description="Descuento monetario; checkout lo ignora", example="0") BigDecimal descuento,
        @NotBlank String metodoPago,
        String observacion,
        String canal,
        String tipoEntrega,
        String direccionEntrega,
        @NotEmpty List<@Valid Item> items) {
    public record Item(@NotNull Long productoId, Long presentacionId, @Min(1) int cantidad) {}
}
