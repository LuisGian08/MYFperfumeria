package com.myf.sales.dto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
public record EstadoVentaRequest(
        @Schema(description = "Acción de estado permitida para el estado actual", example = "ENVIANDO",
                allowableValues = {"ENVIANDO", "ENTREGADO", "CANCELADO"})
        @NotBlank String estado
) {}
