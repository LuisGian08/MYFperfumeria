package com.myf.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record VentaDecantRequest(
        @Min(1) int mililitros,
        @Min(1) int botellaMl,
        String motivo,
        Long usuarioId,
        Long referenciaVentaId,
        Long presentacionId,
        @DecimalMin("0.00") BigDecimal costoUnitario,
        @Min(1) int cantidadDecants,
        @Pattern(regexp = "DECANT_5ML|DECANT_10ML") String tipoPresentacion
) {}
