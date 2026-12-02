package com.myf.inventory.dto;
import jakarta.validation.constraints.Min;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;
public record StockConfigRequest(
        @Schema(description = "Botellas cerradas disponibles", example = "5")
        @Min(0) Integer stockActual,
        @Schema(description = "Mililitros disponibles para decants", example = "120")
        @Min(0) Integer volumenDecantMl,
        @DecimalMin("0.00") BigDecimal costoUnitarioUnd,
        @DecimalMin("0.00") BigDecimal costoUnitarioMl,
        Long usuarioId,
        String motivo
) {}
