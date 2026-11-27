package com.myf.product.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record ProductoRequest(
        Long categoriaId, Long marcaId,
        @NotBlank @Size(max=80) String codigo,
        @NotBlank @Size(max=160) String nombre,
        @Size(max=1200) String descripcion,
        @Size(max=1000) String notasSalida,
        @Size(max=1000) String notasCorazon,
        @Size(max=1000) String notasFondo,
        @NotBlank @Pattern(regexp="HOMBRE|MUJER|UNISEX") String genero,
        String imagenUrl,
        @NotNull @Size(min=3,max=3) List<@Valid PresentacionRequest> presentaciones
) {}
