package com.myf.inventory.service;

import com.myf.inventory.dto.PedidoCompraRequest;
import com.myf.inventory.dto.PedidoCompraResponse;
import com.myf.inventory.dto.ProductoCompraInfo;
import com.myf.inventory.dto.StockAtomizadorDto;
import com.myf.inventory.entity.*;
import com.myf.inventory.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class PedidoCompraService {
    private static final String BOTELLA = "BOTELLA";

    private final PedidoCompraRepository pedidos;
    private final InventarioRepository inventarios;
    private final StockAtomizadorRepository atomizadores;
    private final com.myf.inventory.repository.MovimientoRepository movimientos;
    private final MovimientoAtomizadorRepository movimientosAtomizador;
    private final ProductoCostoClient productos;

    public PedidoCompraService(
            PedidoCompraRepository pedidos,
            InventarioRepository inventarios,
            StockAtomizadorRepository atomizadores,
            com.myf.inventory.repository.MovimientoRepository movimientos,
            MovimientoAtomizadorRepository movimientosAtomizador,
            ProductoCostoClient productos) {
        this.pedidos = pedidos;
        this.inventarios = inventarios;
        this.atomizadores = atomizadores;
        this.movimientos = movimientos;
        this.movimientosAtomizador = movimientosAtomizador;
        this.productos = productos;
    }

    @Transactional
    public PedidoCompraResponse registrar(PedidoCompraRequest request, Long usuarioId) {
        long totalBotellas = request.items().stream()
                .filter(item -> BOTELLA.equals(item.tipo()))
                .mapToLong(PedidoCompraRequest.Item::cantidad)
                .sum();
        if (totalBotellas == 0 && request.costoEnvio().signum() > 0) {
            throw new IllegalArgumentException("Agrega al menos una botella completa para distribuir el costo de envío");
        }

        BigDecimal envioCentimos = request.costoEnvio().movePointRight(2);
        long totalEnvioCentimos = envioCentimos.longValueExact();
        long envioBasePorBotella = totalBotellas == 0 ? 0 : totalEnvioCentimos / totalBotellas;
        long centimosRestantes = totalBotellas == 0 ? 0 : totalEnvioCentimos % totalBotellas;

        PedidoCompra pedido = new PedidoCompra();
        pedido.setCostoEnvio(request.costoEnvio());
        pedido.setObservacion(request.observacion() == null || request.observacion().isBlank()
                ? null : request.observacion().trim());
        pedido.setUsuarioId(usuarioId);

        List<DetallePedidoCompra> detalles = new ArrayList<>();
        BigDecimal totalPedido = BigDecimal.ZERO;
        for (PedidoCompraRequest.Item item : request.items()) {
            validarItem(item);
            ProductoCompraInfo producto = BOTELLA.equals(item.tipo())
                    ? productos.obtener(item.productoId())
                    : null;
            ProductoCompraInfo.Presentacion presentacion = BOTELLA.equals(item.tipo())
                    ? producto.presentaciones().stream()
                            .filter(value -> value.id().equals(item.presentacionId())
                                    && BOTELLA.equals(value.tipo()))
                            .findFirst()
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "La presentación de botella no corresponde al producto seleccionado"))
                    : null;
            if (producto != null && producto.costoBotella() == null) {
                throw new IllegalArgumentException(
                        "Registra una sola vez el costo de botella en la ficha del producto antes de comprarlo");
            }
            BigDecimal costoUnitario = BOTELLA.equals(item.tipo())
                    ? producto.costoBotella()
                    : InventoryCostRules.costoAtomizador(item.tipo());
            BigDecimal envioAsignado = BigDecimal.ZERO;
            if (BOTELLA.equals(item.tipo())) {
                long unidadesConCentimoAdicional = Math.min(centimosRestantes, item.cantidad());
                long importeEnvioCentimos = Math.addExact(
                        Math.multiplyExact(envioBasePorBotella, item.cantidad()),
                        unidadesConCentimoAdicional);
                centimosRestantes -= unidadesConCentimoAdicional;
                envioAsignado = BigDecimal.valueOf(importeEnvioCentimos, 2);
            }
            BigDecimal costoTotal = costoUnitario.multiply(BigDecimal.valueOf(item.cantidad()))
                    .add(envioAsignado).setScale(2, RoundingMode.HALF_UP);

            DetallePedidoCompra detalle = new DetallePedidoCompra();
            detalle.setTipo(item.tipo());
            detalle.setProductoId(producto == null ? null : producto.id());
            detalle.setNombreProducto(BOTELLA.equals(item.tipo())
                    ? producto.nombre() : nombreAtomizador(item.tipo()));
            detalle.setPresentacionId(presentacion == null ? null : presentacion.id());
            detalle.setVolumenMl(presentacion == null ? null : presentacion.volumenMl());
            detalle.setCantidad(item.cantidad());
            detalle.setCostoUnitario(costoUnitario);
            detalle.setCostoEnvioAsignado(envioAsignado);
            detalle.setCostoTotal(costoTotal);
            pedido.addItem(detalle);
            detalles.add(detalle);
            totalPedido = totalPedido.add(costoTotal);
        }
        pedido.setTotalCosto(totalPedido.setScale(2, RoundingMode.HALF_UP));
        pedido = pedidos.save(pedido);

        for (DetallePedidoCompra detalle : detalles) {
            if (BOTELLA.equals(detalle.getTipo())) {
                registrarEntradaBotellas(pedido, detalle, usuarioId);
            } else {
                registrarEntradaAtomizadores(pedido, detalle, usuarioId);
            }
        }
        return response(pedido);
    }

    @Transactional(readOnly = true)
    public List<PedidoCompraResponse> listarPedidos() {
        return pedidos.findTop100ByOrderByFechaPedidoDesc().stream().map(this::response).toList();
    }

    @Transactional(readOnly = true)
    public List<StockAtomizadorDto> listarAtomizadores() {
        return List.of(
                stockAtomizador(InventoryCostRules.FRASCO_5ML),
                stockAtomizador(InventoryCostRules.FRASCO_10ML));
    }

    @Transactional(readOnly = true)
    public List<MovimientoAtomizador> movimientosAtomizadores() {
        return movimientosAtomizador.findAllByOrderByFechaMovimientoDesc();
    }

    private void registrarEntradaBotellas(PedidoCompra pedido, DetallePedidoCompra detalle, Long usuarioId) {
        Inventario inventario = inventarios.findByProductoId(detalle.getProductoId())
                .orElseGet(() -> {
                    Inventario nuevo = new Inventario();
                    nuevo.setProductoId(detalle.getProductoId());
                    return nuevo;
                });
        inventario.setStockActual(Math.addExact(inventario.getStockActual(), detalle.getCantidad()));
        inventarios.save(inventario);

        com.myf.inventory.entity.MovimientoInventario movimiento = new com.myf.inventory.entity.MovimientoInventario();
        movimiento.setProductoId(detalle.getProductoId());
        movimiento.setTipoMovimiento("ENTRADACOMPRA");
        movimiento.setCantidad(detalle.getCantidad());
        movimiento.setUnidad("UND");
        movimiento.setCostoUnitario(detalle.getCostoUnitario());
        movimiento.setPresentacionId(detalle.getPresentacionId());
        movimiento.setUsuarioId(usuarioId);
        movimiento.setMotivo("Pedido de compra #" + pedido.getId() +
                " (envío asignado: S/ " + detalle.getCostoEnvioAsignado() + ")");
        movimientos.save(movimiento);
    }

    private void registrarEntradaAtomizadores(PedidoCompra pedido, DetallePedidoCompra detalle, Long usuarioId) {
        StockAtomizador stock = atomizadores.findByTipo(detalle.getTipo())
                .orElseGet(() -> {
                    StockAtomizador nuevo = new StockAtomizador();
                    nuevo.setTipo(detalle.getTipo());
                    return nuevo;
                });
        stock.setCantidad(Math.addExact(stock.getCantidad(), detalle.getCantidad()));
        atomizadores.save(stock);

        MovimientoAtomizador movimiento = new MovimientoAtomizador();
        movimiento.setTipo(detalle.getTipo());
        movimiento.setTipoMovimiento("ENTRADA_PEDIDO");
        movimiento.setCantidad(detalle.getCantidad());
        movimiento.setCostoUnitario(detalle.getCostoUnitario());
        movimiento.setPedidoCompraId(pedido.getId());
        movimiento.setUsuarioId(usuarioId);
        movimiento.setMotivo("Pedido de compra #" + pedido.getId());
        movimientosAtomizador.save(movimiento);
    }

    private void validarItem(PedidoCompraRequest.Item item) {
        if (item.cantidad() < 1) {
            throw new IllegalArgumentException("La cantidad de cada producto debe ser mayor que cero");
        }
        if (BOTELLA.equals(item.tipo())) {
            if (item.productoId() == null || item.productoId() < 1
                    || item.presentacionId() == null || item.presentacionId() < 1) {
                throw new IllegalArgumentException("Cada perfume debe incluir un producto y una presentación válidos");
            }
        } else {
            InventoryCostRules.costoAtomizador(item.tipo());
        }
    }

    private StockAtomizadorDto stockAtomizador(String tipo) {
        int cantidad = atomizadores.findByTipo(tipo).map(StockAtomizador::getCantidad).orElse(0);
        return new StockAtomizadorDto(tipo, cantidad, InventoryCostRules.costoAtomizador(tipo));
    }

    private String nombreAtomizador(String tipo) {
        return switch (tipo) {
            case InventoryCostRules.FRASCO_5ML -> "Frasco atomizador de 5 ml (etiqueta incluida)";
            case InventoryCostRules.FRASCO_10ML -> "Frasco atomizador de 10 ml (etiqueta incluida)";
            default -> throw new IllegalArgumentException("Tipo de frasco no válido");
        };
    }

    private PedidoCompraResponse response(PedidoCompra pedido) {
        List<PedidoCompraResponse.Item> items = pedido.getItems().stream()
                .map(detalle -> {
                    BigDecimal costoDecant5 = null;
                    BigDecimal costoDecant10 = null;
                    if (BOTELLA.equals(detalle.getTipo()) && detalle.getVolumenMl() != null
                            && detalle.getVolumenMl().signum() > 0) {
                        BigDecimal costoEfectivoBotella = detalle.getCostoUnitario()
                                .add(detalle.getCostoEnvioAsignado()
                                        .divide(BigDecimal.valueOf(detalle.getCantidad()), 6, RoundingMode.HALF_UP));
                        BigDecimal rendimientoMl = detalle.getVolumenMl().multiply(InventoryCostRules.RENDIMIENTO);
                        costoDecant5 = costoEfectivoBotella.multiply(BigDecimal.valueOf(5))
                                .divide(rendimientoMl, 4, RoundingMode.HALF_UP)
                                .add(InventoryCostRules.COSTO_FRASCO_5ML);
                        costoDecant10 = costoEfectivoBotella.multiply(BigDecimal.TEN)
                                .divide(rendimientoMl, 4, RoundingMode.HALF_UP)
                                .add(InventoryCostRules.COSTO_FRASCO_10ML);
                    }
                    return new PedidoCompraResponse.Item(
                            detalle.getTipo(), detalle.getProductoId(), detalle.getNombreProducto(),
                            detalle.getPresentacionId(), detalle.getVolumenMl(), detalle.getCantidad(),
                            detalle.getCostoUnitario(), detalle.getCostoEnvioAsignado(), detalle.getCostoTotal(),
                            costoDecant5, costoDecant10);
                }).toList();
        return new PedidoCompraResponse(pedido.getId(), pedido.getFechaPedido(), pedido.getCostoEnvio(),
                pedido.getTotalCosto(), pedido.getMermaPorcentaje(), pedido.getObservacion(), items);
    }

}
