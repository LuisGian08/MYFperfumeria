package com.myf.inventory.service;

import com.myf.inventory.dto.PedidoCompraRequest;
import com.myf.inventory.dto.PedidoCompraResponse;
import com.myf.inventory.entity.Inventario;
import com.myf.inventory.entity.MovimientoAtomizador;
import com.myf.inventory.entity.MovimientoInventario;
import com.myf.inventory.entity.PedidoCompra;
import com.myf.inventory.entity.StockAtomizador;
import com.myf.inventory.repository.InventarioRepository;
import com.myf.inventory.repository.MovimientoAtomizadorRepository;
import com.myf.inventory.repository.MovimientoRepository;
import com.myf.inventory.repository.PedidoCompraRepository;
import com.myf.inventory.repository.StockAtomizadorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PedidoCompraServiceTest {
    @Mock private PedidoCompraRepository pedidoRepository;
    @Mock private InventarioRepository inventarioRepository;
    @Mock private StockAtomizadorRepository atomizadorRepository;
    @Mock private MovimientoRepository movimientoRepository;
    @Mock private MovimientoAtomizadorRepository movimientoAtomizadorRepository;

    private PedidoCompraService service;

    @BeforeEach
    void setUp() {
        service = new PedidoCompraService(pedidoRepository, inventarioRepository, atomizadorRepository,
                movimientoRepository, movimientoAtomizadorRepository);
    }

    @Test
    void registrarPedidoRecibeBotellasYAtomizadoresYDistribuyeEnvioPorBotella() {
        when(pedidoRepository.save(any(PedidoCompra.class))).thenAnswer(invocation -> {
            PedidoCompra pedido = invocation.getArgument(0);
            ReflectionTestUtils.setField(pedido, "id", 41L);
            return pedido;
        });
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.empty());
        when(inventarioRepository.findByProductoId(8L)).thenReturn(Optional.empty());
        when(inventarioRepository.save(any(Inventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(atomizadorRepository.findByTipo("FRASCO_5ML")).thenReturn(Optional.empty());
        when(atomizadorRepository.save(any(StockAtomizador.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoRepository.save(any(MovimientoInventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoAtomizadorRepository.save(any(MovimientoAtomizador.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PedidoCompraRequest request = new PedidoCompraRequest(new BigDecimal("4.00"), "Primera compra",
                java.util.List.of(
                        new PedidoCompraRequest.Item("BOTELLA", 7L, 70L, 3,
                                new BigDecimal("10.00"), "Perfume A", new BigDecimal("100")),
                        new PedidoCompraRequest.Item("BOTELLA", 8L, 80L, 1,
                                new BigDecimal("20.00"), "Perfume B", new BigDecimal("50")),
                        new PedidoCompraRequest.Item("FRASCO_5ML", null, null, 2,
                                null, null, null)));

        var result = service.registrar(request, 5L);

        assertThat(result.id()).isEqualTo(41L);
        assertThat(result.totalCosto()).isEqualByComparingTo("57.00");
        assertThat(result.items()).extracting(PedidoCompraResponse.Item::costoEnvioAsignado)
                .containsExactly(new BigDecimal("3.00"), new BigDecimal("1.00"), BigDecimal.ZERO);
        assertThat(result.items().get(0).costoEstimadoDecant5()).isEqualByComparingTo("2.0789");
        assertThat(result.items().get(0).costoEstimadoDecant10()).isEqualByComparingTo("3.1579");
        verify(inventarioRepository, times(2)).save(any(Inventario.class));
        verify(atomizadorRepository).save(argThat(stock ->
                stock.getTipo().equals("FRASCO_5ML") && stock.getCantidad() == 2));
        verify(movimientoRepository, times(2)).save(any(MovimientoInventario.class));
        verify(movimientoAtomizadorRepository).save(any(MovimientoAtomizador.class));
    }

    @Test
    void registrarPedidoExigeCostoDeBotellaYNoPermiteEnvioSinBotellas() {
        PedidoCompraRequest.Item bottleWithoutCost = new PedidoCompraRequest.Item(
                "BOTELLA", 7L, 70L, 1, null, "Perfume A", new BigDecimal("100"));
        assertThatThrownBy(() -> service.registrar(
                new PedidoCompraRequest(BigDecimal.ZERO, null, java.util.List.of(bottleWithoutCost)), 5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("costo unitario válido");

        assertThatThrownBy(() -> service.registrar(
                new PedidoCompraRequest(new BigDecimal("2.00"), null,
                        java.util.List.of(new PedidoCompraRequest.Item("FRASCO_5ML", null, null, 1, null, null, null))),
                5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("al menos una botella completa");
        verifyNoInteractions(pedidoRepository, inventarioRepository, atomizadorRepository);
    }
}
