package com.myf.inventory.dto;

import java.math.BigDecimal;

public record StockAtomizadorDto(String tipo, Integer cantidad, BigDecimal costoUnitario) {
}
