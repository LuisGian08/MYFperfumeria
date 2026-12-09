package com.myf.inventory.dto;

public record DisponibilidadPublicaDto(
        Long productoId,
        Integer stockActual,
        Integer stockDecant10,
        Integer stockDecant5,
        Integer volumenDecantMl) {
}
