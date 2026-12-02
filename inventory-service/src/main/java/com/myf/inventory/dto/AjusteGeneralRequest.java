package com.myf.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AjusteGeneralRequest(
        @NotNull @Min(0) Integer stockActual,
        @NotNull @Min(0) Integer stockDecant10,
        @NotNull @Min(0) Integer stockDecant5,
        @NotNull @Min(0) Integer volumenDecantMl,
        @DecimalMin("0.00") BigDecimal costoUnitarioUnd,
        @DecimalMin("0.00") BigDecimal costoUnitarioDecant10,
        @DecimalMin("0.00") BigDecimal costoUnitarioDecant5,
        @DecimalMin("0.00") BigDecimal costoUnitarioMl,
        Long presentacionBotellaId,
        Long presentacionDecant10Id,
        Long presentacionDecant5Id,
        Long usuarioId,
        @NotBlank @Size(max = 1000) String motivo
) {}
