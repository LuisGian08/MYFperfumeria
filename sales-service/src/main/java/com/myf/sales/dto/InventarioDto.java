package com.myf.sales.dto;
public record InventarioDto(Long id,Long productoId,Integer stockActual,Integer stockMinimo,Integer stockDecant10,Integer stockDecant5,Integer volumenDecantMl,Integer volumenDecantMinimoMl){}
