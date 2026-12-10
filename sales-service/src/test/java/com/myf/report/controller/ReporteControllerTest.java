package com.myf.report.controller;

import com.myf.report.dto.ReporteProductoAgrupado;
import com.myf.report.repository.ReporteProductoRepository;
import com.myf.report.repository.ReporteVentaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ReporteControllerTest {
    @Test
    void groupedProductsEndpointReturnsTopProductsAcrossPresentations() {
        ReporteVentaRepository sales = mock(ReporteVentaRepository.class);
        ReporteProductoRepository products = mock(ReporteProductoRepository.class);
        List<ReporteProductoAgrupado> expected = List.of(
                new ReporteProductoAgrupado(12L, "Perfume de prueba", 15L, new BigDecimal("250.00")));
        when(products.findTopGroupedByProduct(PageRequest.of(0, 10))).thenReturn(expected);
        ReporteController controller = new ReporteController(sales, products);

        Object result = controller.productos(null, true);

        assertThat(result).isEqualTo(expected);
        verify(products).findTopGroupedByProduct(PageRequest.of(0, 10));
        verify(products, never()).findTop10ByOrderByCantidadVendidaDesc();
    }

    @Test
    void productsEndpointKeepsExistingDefaultBehavior() {
        ReporteVentaRepository sales = mock(ReporteVentaRepository.class);
        ReporteProductoRepository products = mock(ReporteProductoRepository.class);
        ReporteController controller = new ReporteController(sales, products);

        controller.productos(null, false);

        verify(products).findTop10ByOrderByCantidadVendidaDesc();
        verify(products, never()).findTopGroupedByProduct(any());
    }
}
