package com.myf.sales.service;

import com.myf.sales.config.RabbitConfig;
import com.myf.sales.dto.VentaRequest;
import com.myf.sales.entity.DetalleVenta;
import com.myf.sales.entity.Venta;
import com.myf.sales.repository.VentaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

@ExtendWith(MockitoExtension.class)
class VentaServiceTest {
    private static final String PRODUCT_URL = "http://product.test";
    private static final String INVENTORY_URL = "http://inventory.test";

    @Mock
    private VentaRepository ventaRepository;
    @Mock
    private RabbitTemplate rabbitTemplate;

    private MockRestServiceServer restServer;
    private VentaService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        restServer = MockRestServiceServer.bindTo(builder).build();
        service = new VentaService(ventaRepository, builder, rabbitTemplate,
                JsonMapper.builder().build(), PRODUCT_URL, INVENTORY_URL);
    }

    @Test
    void checkoutRecalculaImporteIgnoraDescuentoYDescuentaInventario() {
        stubRepositoriesForSuccessfulCreate();
        expectAvailableBottleAndInventory(5);
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/1/salida"))
                .andExpect(method(POST))
                .andExpect(content().json("{\"cantidad\":2}", false))
                .andRespond(withSuccess());

        Venta venta = service.crear(checkoutRequest(new BigDecimal("999.00"), 2), true, 7L);

        assertThat(venta.getSubtotal()).isEqualByComparingTo("160.00");
        assertThat(venta.getDescuento()).isEqualByComparingTo("0");
        assertThat(venta.getTotal()).isEqualByComparingTo("160.00");
        assertThat(venta.getEstado()).isEqualTo("PENDIENTE");
        assertThat(venta.getCanal()).isEqualTo("WEB");
        assertThat(venta.getDetalles()).hasSize(1);
        assertThat(venta.getDetalles().get(0).getPrecioUnitario()).isEqualByComparingTo("80.00");

        ArgumentCaptor<Venta> captor = ArgumentCaptor.forClass(Venta.class);
        verify(ventaRepository).save(captor.capture());
        assertThat(captor.getValue()).isSameAs(venta);
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.EXCHANGE), eq("sale.created"), any(String.class));
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.EXCHANGE), eq("order.created"), any(String.class));
        restServer.verify();
    }

    @Test
    void checkoutConStockInsuficienteNoGuardaVentaNiDescuentaInventario() {
        expectAvailableBottleAndInventory(1);

        assertThatThrownBy(() -> service.crear(checkoutRequest(BigDecimal.ZERO, 2), true, 7L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Stock insuficiente")
                .hasMessageContaining("hay 1 botella(s) disponible(s)")
                .hasMessageContaining("se solicitaron 2");

        verify(ventaRepository, never()).save(any(Venta.class));
        verifyNoInteractions(rabbitTemplate);
        restServer.verify();
    }

    @Test
    void checkoutDeDecantsAbreBotellaSelladaCuandoFaltaVolumen() {
        stubRepositoriesForSuccessfulCreate();
        expectAvailableBottleAndInventory(1, 5);
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/1/decant/venta"))
                .andExpect(method(POST))
                .andExpect(content().json("{\"mililitros\":20,\"cantidadDecants\":2,\"tipoPresentacion\":\"DECANT_10ML\",\"botellaMl\":100}", false))
                .andRespond(withSuccess());

        VentaRequest request = new VentaRequest(BigDecimal.ZERO, "YAPE", "Pedido de prueba", "WEB", "RECOJO", "Avenida de prueba 123",
                java.util.List.of(new VentaRequest.Item(1L, 12L, 2)), null);
        Venta venta = service.crear(request, true, 7L);

        assertThat(venta.getDetalles()).hasSize(1);
        assertThat(venta.getTipoEntrega()).isEqualTo("DELIVERY");
        restServer.verify();
    }

    @Test
    void checkoutDeDecantsUsaStockPreparadoAntesDeMililitrosLibres() {
        stubRepositoriesForSuccessfulCreate();
        expectAvailableBottleAndInventory(0, 10, 1, 0);
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/1/decant/venta"))
                .andExpect(method(POST))
                .andExpect(content().json("{\"cantidadDecants\":2,\"tipoPresentacion\":\"DECANT_10ML\"}", false))
                .andRespond(withSuccess());
        VentaRequest request = new VentaRequest(BigDecimal.ZERO, "YAPE", "Pedido de prueba", "WEB", "DELIVERY", "Avenida de prueba 123",
                java.util.List.of(new VentaRequest.Item(1L, 12L, 2)), null);

        service.crear(request, true, 7L);

        restServer.verify();
    }

    @Test
    void checkoutDeDecantsRechazaSiElVolumenYLasBotellasSelladasNoAlcanzan() {
        expectAvailableBottleAndInventory(0, 5);
        VentaRequest request = new VentaRequest(BigDecimal.ZERO, "YAPE", "Pedido de prueba", "WEB", "DELIVERY", "Avenida de prueba 123",
                java.util.List.of(new VentaRequest.Item(1L, 12L, 2)), null);

        assertThatThrownBy(() -> service.crear(request, true, 7L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Stock insuficiente")
                .hasMessageContaining("decant 10 ml: 0 disponible(s), solicitado(s) 2");

        verify(ventaRepository, never()).save(any(Venta.class));
        restServer.verify();
    }

    @Test
    void ventaAdministrativaRechazaDescuentoMayorAlSubtotalSinGuardarVenta() {
        expectAvailableBottleAndInventory(5);
        VentaRequest request = new VentaRequest(new BigDecimal("200.00"), "YAPE",
                "Prueba de descuento", "ADMIN", null, null,
                java.util.List.of(new VentaRequest.Item(1L, 11L, 1)), sampleCustomer());

        assertThatThrownBy(() -> service.crear(request, false, 8L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Descuento inválido");

        verify(ventaRepository, never()).save(any(Venta.class));
        verifyNoInteractions(rabbitTemplate);
        restServer.verify();
    }

    @Test
    void ventaAdministrativaRequiereDatosDelCliente() {
        VentaRequest request = new VentaRequest(BigDecimal.ZERO, "EFECTIVO", null, "ADMIN", null, null,
                java.util.List.of(new VentaRequest.Item(1L, 11L, 1)), null);

        assertThatThrownBy(() -> service.crear(request, false, 8L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Debes ingresar los datos del cliente para registrar la venta");

        verifyNoInteractions(ventaRepository, rabbitTemplate);
        restServer.verify();
    }

    @Test
    void ventaAdministrativaGuardaDatosDelComprador() {
        stubRepositoriesForSuccessfulCreate();
        expectAvailableBottleAndInventory(5);
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/1/salida"))
                .andExpect(method(POST))
                .andExpect(content().json("{\"cantidad\":1}", false))
                .andRespond(withSuccess());
        VentaRequest request = new VentaRequest(BigDecimal.ZERO, "EFECTIVO", null, "ADMIN", null, null,
                java.util.List.of(new VentaRequest.Item(1L, 11L, 1)),
                new VentaRequest.Cliente(" Ana ", " Perez ", "12345678", "ANA@example.com", "987654321", "Ate"));

        Venta venta = service.crear(request, false, 8L);

        assertThat(venta.getClienteNombre()).isEqualTo("Ana");
        assertThat(venta.getClienteApellido()).isEqualTo("Perez");
        assertThat(venta.getClienteDni()).isEqualTo("12345678");
        assertThat(venta.getClienteCorreo()).isEqualTo("ana@example.com");
        assertThat(venta.getClienteTelefono()).isEqualTo("987654321");
        assertThat(venta.getClienteDireccion()).isEqualTo("Ate");
        assertThat(venta.getCanal()).isEqualTo("ADMIN");
        assertThat(venta.getEstado()).isEqualTo("ENVIANDO");
        assertThat(venta.getEstadoPago()).isEqualTo("PAGADO");
        restServer.verify();
    }

    @Test
    void actualizarPagoYComprobantePersisteLaVenta() {
        Venta venta = new Venta();
        ReflectionTestUtils.setField(venta, "id", 101L);
        venta.setCanal("WEB");
        venta.setEstado("PENDIENTE");
        when(ventaRepository.findById(101L)).thenReturn(Optional.of(venta));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.guardarComprobante(101L, "/comprobantes/pago.jpg");
        service.cambiarEstadoPago(101L, "pagado");

        assertThat(venta.getEstadoPago()).isEqualTo("PAGADO");
        assertThat(venta.getEstado()).isEqualTo("CONFIRMADO");
        assertThat(venta.getComprobanteUrl()).isEqualTo("/comprobantes/pago.jpg");
        verify(ventaRepository, times(2)).save(venta);
    }

    @Test
    void pagoInvalidoYComprobanteEnPedidoCanceladoSonRechazados() {
        Venta venta = new Venta();
        ReflectionTestUtils.setField(venta, "id", 101L);
        venta.setCanal("WEB");
        venta.setEstado("CANCELADO");
        when(ventaRepository.findById(101L)).thenReturn(Optional.of(venta));

        assertThatThrownBy(() -> service.cambiarEstadoPago(101L, "DESCONOCIDO"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El pago solo puede confirmarse desde el comprobante");
        assertThatThrownBy(() -> service.cambiarEstadoPago(101L, "PAGADO"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pedido cancelado");
        assertThatThrownBy(() -> service.guardarComprobante(101L, "/comprobantes/pago.jpg"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pedido cancelado");

        verify(ventaRepository, never()).save(any(Venta.class));
    }

    @Test
    void noPermiteConfirmarPagoSinComprobante() {
        Venta venta = new Venta();
        ReflectionTestUtils.setField(venta, "id", 101L);
        venta.setCanal("WEB");
        venta.setEstado("PENDIENTE");
        when(ventaRepository.findById(101L)).thenReturn(Optional.of(venta));

        assertThatThrownBy(() -> service.confirmarPago(101L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El pedido no tiene un comprobante para confirmar");

        verify(ventaRepository, never()).save(any(Venta.class));
    }

    @Test
    void soloPermiteAvanzarElPedidoPorLasTransicionesDefinidas() {
        Venta venta = new Venta();
        ReflectionTestUtils.setField(venta, "id", 101L);
        venta.setCanal("WEB");
        venta.setEstado("CONFIRMADO");
        venta.setEstadoPago("PAGADO");
        when(ventaRepository.findById(101L)).thenReturn(Optional.of(venta));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.cambiarEstado(101L, "ENVIANDO");

        assertThat(venta.getEstado()).isEqualTo("ENVIANDO");
        assertThatThrownBy(() -> service.cambiarEstado(101L, "PENDIENTE"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Transición de estado no permitida");
        verify(ventaRepository, times(1)).save(venta);
    }

    @Test
    void noPermiteEnviarPedidoConfirmadoSiElPagoSiguePendiente() {
        Venta venta = new Venta();
        ReflectionTestUtils.setField(venta, "id", 101L);
        venta.setCanal("WEB");
        venta.setEstado("CONFIRMADO");
        venta.setEstadoPago("PENDIENTE");
        when(ventaRepository.findById(101L)).thenReturn(Optional.of(venta));

        assertThatThrownBy(() -> service.cambiarEstado(101L, "ENVIANDO"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Confirma el pago antes de marcar el pedido como enviando");

        verify(ventaRepository, never()).save(any(Venta.class));
    }

    @Test
    void reintentarCancelacionTrasReintegroParcialNoDuplicaElPrimerReintegro() {
        Venta venta = new Venta();
        ReflectionTestUtils.setField(venta, "id", 101L);
        venta.setNumeroVenta("V-TEST-101");
        venta.setEstado("ENVIANDO");
        venta.addDetalle(detalle(1L, "BOTELLA", 100, 1));
        venta.addDetalle(detalle(2L, "DECANT_10ML", 10, 1));
        when(ventaRepository.findById(101L)).thenReturn(Optional.of(venta));
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AtomicInteger reintegrosBotella = new AtomicInteger();
        AtomicInteger stockBotellaReintegrado = new AtomicInteger();
        AtomicInteger decantsReintegrados = new AtomicInteger();
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/1/ajuste/positivo"))
                .andExpect(method(POST))
                .andRespond(request -> {
                    reintegrosBotella.incrementAndGet();
                    stockBotellaReintegrado.incrementAndGet();
                    return withSuccess().createResponse(request);
                });
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/2/decant/stock/ajuste/positivo"))
                .andExpect(method(POST))
                .andRespond(withServerError());
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/1/ajuste/negativo"))
                .andExpect(method(POST))
                .andRespond(request -> {
                    stockBotellaReintegrado.decrementAndGet();
                    return withSuccess().createResponse(request);
                });
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/1/ajuste/positivo"))
                .andExpect(method(POST))
                .andRespond(request -> {
                    reintegrosBotella.incrementAndGet();
                    stockBotellaReintegrado.incrementAndGet();
                    return withSuccess().createResponse(request);
                });
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/2/decant/stock/ajuste/positivo"))
                .andExpect(method(POST))
                .andExpect(content().json("{\"cantidad\":1,\"tipoPresentacion\":\"DECANT_10ML\"}", false))
                .andRespond(request -> {
                    decantsReintegrados.incrementAndGet();
                    return withSuccess().createResponse(request);
                });

        assertThatThrownBy(() -> service.cambiarEstado(101L, "CANCELADO"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("se revirtieron los movimientos completados");
        service.cambiarEstado(101L, "CANCELADO");

        assertThat(reintegrosBotella).hasValue(2);
        assertThat(stockBotellaReintegrado).hasValue(1);
        assertThat(decantsReintegrados).hasValue(1);
        assertThat(venta.getStockReintegrado()).isTrue();
        assertThat(venta.getEstado()).isEqualTo("CANCELADO");
        restServer.verify();
    }

    private DetalleVenta detalle(Long productoId, String tipo, int volumenMl, int cantidad) {
        DetalleVenta detalle = new DetalleVenta();
        detalle.setProductoId(productoId);
        detalle.setPresentacionId(productoId + 10);
        detalle.setNombreProducto("Producto " + productoId);
        detalle.setTipoPresentacion(tipo);
        detalle.setVolumenMl(BigDecimal.valueOf(volumenMl));
        detalle.setCantidad(cantidad);
        detalle.setPrecioUnitario(BigDecimal.TEN);
        detalle.setSubtotal(BigDecimal.TEN);
        return detalle;
    }

    private void expectAvailableBottleAndInventory(int stock) {
        expectAvailableBottleAndInventory(stock, 0);
    }

    private void expectAvailableBottleAndInventory(int stock, int volumeMl) {
        expectAvailableBottleAndInventory(stock, volumeMl, 0, 0);
    }

    private void expectAvailableBottleAndInventory(int stock, int volumeMl, int decants10, int decants5) {
        restServer.expect(requestTo(PRODUCT_URL + "/internal/api/productos/1"))
                .andExpect(method(GET))
                .andRespond(withSuccess("""
                        {
                          "id": 1,
                          "codigo": "MYF-001",
                          "nombre": "Perfume de prueba",
                          "estado": "ACTIVO",
                          "presentaciones": [
                            {
                              "id": 11,
                              "tipo": "BOTELLA",
                              "volumenMl": 100,
                              "precio": 80,
                              "estado": "ACTIVO"
                            },
                            {"id": 12, "tipo": "DECANT_10ML", "volumenMl": 10, "precio": 25, "estado": "ACTIVO"},
                            {"id": 13, "tipo": "DECANT_5ML", "volumenMl": 5, "precio": 15, "estado": "ACTIVO"}
                          ]
                        }
                        """, org.springframework.http.MediaType.APPLICATION_JSON));
        restServer.expect(requestTo(INVENTORY_URL + "/api/inventario/1"))
                .andExpect(method(GET))
                .andRespond(withSuccess("""
                        {
                          "id": 1,
                          "productoId": 1,
                          "stockActual": %d,
                          "stockMinimo": 1,
                          "stockDecant10": %d,
                          "stockDecant5": %d,
                          "volumenDecantMl": %d,
                          "volumenDecantMinimoMl": 10
                        }
                        """.formatted(stock, decants10, decants5, volumeMl), org.springframework.http.MediaType.APPLICATION_JSON));
    }

    private void stubRepositoriesForSuccessfulCreate() {
        when(ventaRepository.save(any(Venta.class))).thenAnswer(invocation -> {
            Venta venta = invocation.getArgument(0);
            ReflectionTestUtils.setField(venta, "id", 101L);
            return venta;
        });
    }

    private VentaRequest checkoutRequest(BigDecimal descuento, int cantidad) {
        return new VentaRequest(descuento, "YAPE", "Pedido de prueba", "WEB", "DELIVERY",
                "Avenida de prueba 123", java.util.List.of(new VentaRequest.Item(1L, 11L, cantidad)), null);
    }

    private VentaRequest.Cliente sampleCustomer() {
        return new VentaRequest.Cliente("Ana", "Pérez", "12345678", "ana@example.com", "987654321", null);
    }
}
