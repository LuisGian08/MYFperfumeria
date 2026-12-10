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
        @NotEmpty List<@Valid Item> items,
        @Valid Cliente cliente) {
    public record Item(@NotNull Long productoId, Long presentacionId, @Min(1) int cantidad) {}

    public record Cliente(
            @NotBlank @Size(max = 100) String nombre,
            @NotBlank @Size(max = 100) String apellido,
            @NotBlank @Pattern(regexp = "^[0-9]{8}$", message = "El DNI debe tener exactamente 8 dígitos") String dni,
            @NotBlank @Email @Size(max = 150) String correo,
            @NotBlank @Pattern(regexp = "^[0-9]{9}$", message = "El celular debe tener exactamente 9 dígitos") String telefono,
            @Size(max = 500) String direccion) {}
}
