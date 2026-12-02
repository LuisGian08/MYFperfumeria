package com.myf.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record StockDecantRequest(
        @Min(1) int cantidad,
        @NotBlank @Pattern(regexp = "DECANT_5ML|DECANT_10ML") String tipoPresentacion,
        @NotNull Long presentacionId,
        String motivo,
        Long usuarioId,
        Long referenciaVentaId,
        @DecimalMin("0.00") BigDecimal costoUnitarioDecant,
        @DecimalMin("0.00") BigDecimal costoUnitarioMl
) {}
