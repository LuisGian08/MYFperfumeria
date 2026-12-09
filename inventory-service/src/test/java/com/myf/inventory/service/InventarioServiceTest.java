package com.myf.inventory.service;

import com.myf.inventory.config.RabbitConfig;
import com.myf.inventory.dto.AjusteGeneralRequest;
import com.myf.inventory.dto.AbrirBotellaRequest;
import com.myf.inventory.dto.DisponibilidadPublicaDto;
import com.myf.inventory.dto.MovimientoDecantRequest;
import com.myf.inventory.dto.StockDecantRequest;
import com.myf.inventory.dto.VentaDecantRequest;
import com.myf.inventory.entity.Inventario;
import com.myf.inventory.entity.MovimientoInventario;
import com.myf.inventory.entity.StockAtomizador;
import com.myf.inventory.repository.InventarioRepository;
import com.myf.inventory.repository.MovimientoRepository;
import com.myf.inventory.repository.MovimientoAtomizadorRepository;
import com.myf.inventory.repository.StockAtomizadorRepository;
import com.myf.inventory.event.StockLowEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventarioServiceTest {
    @Mock
    private InventarioRepository inventarioRepository;
    @Mock
    private MovimientoRepository movimientoRepository;
    @Mock
    private StockAtomizadorRepository stockAtomizadorRepository;
    @Mock
    private MovimientoAtomizadorRepository movimientoAtomizadorRepository;
    @Mock
    private RabbitTemplate rabbitTemplate;
    @Mock
    private JsonMapper jsonMapper;

    private InventarioService service;

    @BeforeEach
    void setUp() {
        service = new InventarioService(inventarioRepository, movimientoRepository, stockAtomizadorRepository,
                movimientoAtomizadorRepository, rabbitTemplate, jsonMapper);
    }

    @Test
    void disponibilidadPublicaDevuelveSoloCantidadesDeStock() {
        Inventario inventario = inventario(3, 25);
        inventario.setStockDecant10(2);
        inventario.setStockDecant5(1);
        when(inventarioRepository.findAll()).thenReturn(List.of(inventario));

        assertThat(service.disponibilidadPublica())
                .containsExactly(new DisponibilidadPublicaDto(7L, 3, 2, 1, 25));
    }

    @Test
    void abrirBotellaMueveUnaUnidadAlVolumenDeDecantsYRegistraAmbosMovimientos() throws Exception {
        when(jsonMapper.writeValueAsString(any(StockLowEvent.class))).thenReturn("{}");
        when(inventarioRepository.save(any(Inventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoRepository.save(any(MovimientoInventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Inventario inventario = inventario(10, 0);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));

        Inventario resultado = service.abrirBotellaParaDecants(
                7L, new AbrirBotellaRequest(100, "Preparar decants", 3L));

        assertThat(resultado.getStockActual()).isEqualTo(9);
        assertThat(resultado.getVolumenDecantMl()).isEqualTo(100);

        ArgumentCaptor<MovimientoInventario> captor = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientoRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(MovimientoInventario::getTipoMovimiento)
                .containsExactly("APERTURABOTELLA", "AJUSTEPOSITIVO");
        assertThat(captor.getAllValues())
                .extracting(MovimientoInventario::getCantidad)
                .containsExactly(1, 100);
        assertThat(captor.getAllValues())
                .extracting(MovimientoInventario::getUnidad)
                .containsExactly("UND", "ML");
        verify(inventarioRepository).save(inventario);
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.EXCHANGE), eq("stock.recovered"), eq("{}"));
    }

    @Test
    void salidaDeBotellaRechazaCantidadMayorAlStockSinModificarDatos() {
        Inventario inventario = inventario(1, 0);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));

        assertThatThrownBy(() -> service.salida(7L,
                new com.myf.inventory.dto.MovimientoRequest(2, "Venta", 3L, 10L, 11L, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Stock insuficiente");

        assertThat(inventario.getStockActual()).isEqualTo(1);
        verify(inventarioRepository, never()).save(any(Inventario.class));
        verify(movimientoRepository, never()).save(any(MovimientoInventario.class));
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void salidaDeDecantRestaMililitrosYRegistraUnidadCorrecta() {
        Inventario inventario = inventario(5, 50);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));
        when(inventarioRepository.save(any(Inventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoRepository.save(any(MovimientoInventario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Inventario resultado = service.salidaDecant(7L,
                new MovimientoDecantRequest(10, "Venta decant", 3L, 10L, 12L, null));

        assertThat(resultado.getVolumenDecantMl()).isEqualTo(40);
        assertThat(resultado.getStockActual()).isEqualTo(5);
        ArgumentCaptor<MovimientoInventario> captor = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientoRepository).save(captor.capture());
        assertThat(captor.getValue().getTipoMovimiento()).isEqualTo("SALIDAVENTA");
        assertThat(captor.getValue().getUnidad()).isEqualTo("ML");
        assertThat(captor.getValue().getCantidad()).isEqualTo(10);
    }

    @Test
    void ventaDecantAbreUnaBotellaYUsaSoloElVolumenNecesario() throws Exception {
        when(jsonMapper.writeValueAsString(any())).thenReturn("{}");
        when(inventarioRepository.save(any(Inventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        StockAtomizador atomizador = atomizador("FRASCO_10ML", 1);
        when(stockAtomizadorRepository.findByTipo("FRASCO_10ML")).thenReturn(Optional.of(atomizador));
        when(stockAtomizadorRepository.save(any(StockAtomizador.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoRepository.save(any(MovimientoInventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoAtomizadorRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        Inventario inventario = inventario(3, 4);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));

        Inventario resultado = service.salidaDecantVenta(7L,
                new VentaDecantRequest(10, 100, "Venta V-101", 3L, 101L, 12L, null, 1, "DECANT_10ML"));

        assertThat(resultado.getStockActual()).isEqualTo(2);
        assertThat(resultado.getVolumenDecantMl()).isEqualTo(94);
        assertThat(atomizador.getCantidad()).isZero();
        ArgumentCaptor<MovimientoInventario> captor = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientoRepository, times(3)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(MovimientoInventario::getTipoMovimiento)
                .containsExactly("APERTURABOTELLA", "AJUSTEPOSITIVO", "SALIDAVENTA");
        assertThat(captor.getAllValues()).extracting(MovimientoInventario::getCantidad)
                .containsExactly(1, 100, 10);
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.EXCHANGE), eq("inventory.bottle-opened"), eq("{}"));
    }

    @Test
    void ventaDecantAbreVariasBotellasSoloSiSeNecesitan() throws Exception {
        when(jsonMapper.writeValueAsString(any())).thenReturn("{}");
        when(inventarioRepository.save(any(Inventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        StockAtomizador atomizador = atomizador("FRASCO_10ML", 22);
        when(stockAtomizadorRepository.findByTipo("FRASCO_10ML")).thenReturn(Optional.of(atomizador));
        when(stockAtomizadorRepository.save(any(StockAtomizador.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoRepository.save(any(MovimientoInventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoAtomizadorRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        Inventario inventario = inventario(5, 0);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));

        Inventario resultado = service.salidaDecantVenta(7L,
                new VentaDecantRequest(220, 100, "Venta V-102", 3L, 102L, 12L, null, 22, "DECANT_10ML"));

        assertThat(resultado.getStockActual()).isEqualTo(2);
        assertThat(resultado.getVolumenDecantMl()).isEqualTo(80);
        assertThat(atomizador.getCantidad()).isZero();
        ArgumentCaptor<MovimientoInventario> captor = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientoRepository, times(3)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(MovimientoInventario::getCantidad)
                .containsExactly(3, 300, 220);
    }

    @Test
    void ventaDecantConsumeStockPreparadoAntesDeUsarMililitrosLibres() {
        Inventario inventario = inventario(0, 10);
        inventario.setStockDecant10(1);
        StockAtomizador atomizador = atomizador("FRASCO_10ML", 1);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));
        when(inventarioRepository.save(any(Inventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(stockAtomizadorRepository.findByTipo("FRASCO_10ML")).thenReturn(Optional.of(atomizador));
        when(stockAtomizadorRepository.save(any(StockAtomizador.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoRepository.save(any(MovimientoInventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoAtomizadorRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Inventario resultado = service.salidaDecantVenta(7L,
                new VentaDecantRequest(20, 100, "Venta V-104", 3L, 104L, 12L, null, 2, "DECANT_10ML"));

        assertThat(resultado.getStockDecant10()).isZero();
        assertThat(resultado.getVolumenDecantMl()).isZero();
        assertThat(resultado.getStockActual()).isZero();
        assertThat(atomizador.getCantidad()).isZero();
        ArgumentCaptor<MovimientoInventario> captor = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientoRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(MovimientoInventario::getUnidad).containsExactly("UND", "ML");
        assertThat(captor.getAllValues()).extracting(MovimientoInventario::getCantidad).containsExactly(1, 10);
    }

    @Test
    void ventaDecantRechazaSiNoHayAtomizadoresParaPrepararLaParteSinStockPrevio() {
        Inventario inventario = inventario(1, 20);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));
        when(stockAtomizadorRepository.findByTipo("FRASCO_10ML")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.salidaDecantVenta(7L,
        new VentaDecantRequest(10, 100, "Venta", 3L, 105L, 12L, null, 1, "DECANT_10ML")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("No hay frascos atomizadores disponibles");

        assertThat(inventario.getStockActual()).isEqualTo(1);
        assertThat(inventario.getVolumenDecantMl()).isEqualTo(20);
        verify(inventarioRepository, never()).save(any(Inventario.class));
        verifyNoInteractions(movimientoRepository, movimientoAtomizadorRepository);
    }

    @Test
    void prepararDecantsRestaMililitrosLibresYRegistraAmbosMovimientos() {
        Inventario inventario = inventario(0, 50);
        StockAtomizador stockAtomizador = new StockAtomizador();
        stockAtomizador.setTipo("FRASCO_5ML");
        stockAtomizador.setCantidad(3);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));
        when(inventarioRepository.save(any(Inventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(stockAtomizadorRepository.findByTipo("FRASCO_5ML")).thenReturn(Optional.of(stockAtomizador));
        when(stockAtomizadorRepository.save(any(StockAtomizador.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoRepository.save(any(MovimientoInventario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Inventario resultado = service.ingresarStockDecant(7L,
                new StockDecantRequest(3, "DECANT_5ML", 13L, "Preparación", 3L, null, null, null));

        assertThat(resultado.getStockDecant5()).isEqualTo(3);
        assertThat(resultado.getVolumenDecantMl()).isEqualTo(35);
        assertThat(stockAtomizador.getCantidad()).isZero();
        ArgumentCaptor<MovimientoInventario> captor = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientoRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(MovimientoInventario::getTipoMovimiento)
                .containsExactly("AJUSTENEGATIVO", "AJUSTEPOSITIVO");
        assertThat(captor.getAllValues()).extracting(MovimientoInventario::getCantidad).containsExactly(15, 3);
        verify(movimientoAtomizadorRepository).save(argThat(m ->
                m.getTipo().equals("FRASCO_5ML") &&
                        m.getTipoMovimiento().equals("CONSUMO_PREPARACION") &&
                        m.getCantidad() == 3));
    }

    @Test
    void prepararDecantsRechazaSiNoHaySuficientesFrascosSinModificarInventario() {
        Inventario inventario = inventario(0, 50);
        StockAtomizador stockAtomizador = new StockAtomizador();
        stockAtomizador.setTipo("FRASCO_10ML");
        stockAtomizador.setCantidad(1);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));
        when(stockAtomizadorRepository.findByTipo("FRASCO_10ML")).thenReturn(Optional.of(stockAtomizador));

        assertThatThrownBy(() -> service.ingresarStockDecant(7L,
                new StockDecantRequest(2, "DECANT_10ML", 13L, "Preparación", 3L, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("hay 1 disponible(s) y se necesitan 2");

        assertThat(inventario.getVolumenDecantMl()).isEqualTo(50);
        assertThat(inventario.getStockDecant10()).isZero();
        assertThat(stockAtomizador.getCantidad()).isEqualTo(1);
        verify(inventarioRepository, never()).save(any(Inventario.class));
        verifyNoInteractions(movimientoRepository, movimientoAtomizadorRepository);
    }

    @Test
    void ajusteGeneralActualizaTodasLasExistenciasYRegistraElMotivo() {
        when(jsonMapper.writeValueAsString(any(StockLowEvent.class))).thenReturn("{}");
        when(inventarioRepository.save(any(Inventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoRepository.save(any(MovimientoInventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Inventario inventario = inventario(2, 25);
        inventario.setStockDecant10(2);
        inventario.setStockDecant5(1);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));

        Inventario resultado = service.ajustarGeneral(7L,
                new AjusteGeneralRequest(3, 5, 0, 40, null, null, null, null,
                        11L, 12L, 13L, 3L, "Conteo físico"));

        assertThat(resultado.getStockActual()).isEqualTo(3);
        assertThat(resultado.getStockDecant10()).isEqualTo(5);
        assertThat(resultado.getStockDecant5()).isZero();
        assertThat(resultado.getVolumenDecantMl()).isEqualTo(40);
        ArgumentCaptor<MovimientoInventario> captor = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientoRepository, times(4)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(MovimientoInventario::getMotivo)
                .containsOnly("Conteo físico");
        assertThat(captor.getAllValues()).extracting(MovimientoInventario::getCantidad)
                .containsExactly(1, 3, 1, 15);
    }

    @Test
    void ventaDecantSinVolumenNiBotellasSelladasNoModificaElInventario() {
        Inventario inventario = inventario(0, 0);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));

        assertThatThrownBy(() -> service.salidaDecantVenta(7L,
                new VentaDecantRequest(10, 100, "Venta", 3L, 103L, 12L, null, 1, "DECANT_10ML")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no hay botellas selladas");

        verify(inventarioRepository, never()).save(any(Inventario.class));
        verifyNoInteractions(movimientoRepository, rabbitTemplate);
    }

    @Test
    void entradaConStockSobreElMinimoNoPublicaUnaRecuperacionSiNuncaEstuvoBajoMinimo() {
        Inventario inventario = inventario(10, 50);
        when(inventarioRepository.findByProductoId(7L)).thenReturn(Optional.of(inventario));
        when(inventarioRepository.save(any(Inventario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movimientoRepository.save(any(MovimientoInventario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.entrada(7L, new com.myf.inventory.dto.MovimientoRequest(1, "ReposiciÃ³n",3L,null,null,null));

        verifyNoInteractions(rabbitTemplate);
    }

    private Inventario inventario(int botellas, int mililitros) {
        Inventario inventario = new Inventario();
        inventario.setProductoId(7L);
        inventario.setStockActual(botellas);
        inventario.setVolumenDecantMl(mililitros);
        return inventario;
    }

    private StockAtomizador atomizador(String tipo, int cantidad) {
        StockAtomizador atomizador = new StockAtomizador();
        atomizador.setTipo(tipo);
        atomizador.setCantidad(cantidad);
        return atomizador;
    }
}

