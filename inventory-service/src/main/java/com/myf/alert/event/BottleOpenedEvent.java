package com.myf.alert.event;

public record BottleOpenedEvent(
        Long productoId,
        int botellasAbiertas,
        int botellaMl,
        Long referenciaVentaId,
        String mensaje
) {}
