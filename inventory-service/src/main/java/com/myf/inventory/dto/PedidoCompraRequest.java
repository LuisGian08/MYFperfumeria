package com.myf.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record PedidoCompraRequest(
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal costoEnvio,
        @Size(max = 1000) String observacion,
        @NotEmpty List<@NotNull @Valid Item> items
) {
    public record Item(
            @NotBlank @Pattern(regexp = "BOTELLA|FRASCO_5ML|FRASCO_10ML") String tipo,
            Long productoId,
            Long presentacionId,
            @Min(1) int cantidad,
            @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal costoUnitario,
            String nombreProducto,
            @DecimalMin("0.01") @Digits(integer = 6, fraction = 2) BigDecimal volumenMl
    ) {}
}
