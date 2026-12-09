package com.myf.inventory.controller;

import com.myf.inventory.dto.*;
import com.myf.inventory.service.InventarioService;
import com.myf.inventory.service.PedidoCompraService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/inventario")
@Tag(name = "Inventario", description = "Consulta de disponibilidad y operaciones de stock de botellas y decants.")
@OpenAPIDefinition(info = @Info(title = "MYF Perfumes - Inventario", version = "1.0.0",
        description = "Gestión de unidades cerradas, volumen para decants y movimientos de inventario."))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT",
        description = "Token JWT obtenido en el servicio de autenticación.")
public class InventarioController {
    private final InventarioService service;
    private final PedidoCompraService pedidoCompraService;
    public InventarioController(InventarioService service, PedidoCompraService pedidoCompraService) {
        this.service = service;
        this.pedidoCompraService = pedidoCompraService;
    }

    @GetMapping
    @Operation(summary = "Consultar inventario", description = "Devuelve las existencias detalladas para administración.",
            security = @SecurityRequirement(name = "bearerAuth"))
    public Object listar() { return service.listar(); }

    @GetMapping("/atomizadores")
    @Operation(summary = "Consultar stock de atomizadores", description = "Devuelve existencias de frascos de 5 ml y 10 ml.")
    public ResponseEntity<List<StockAtomizadorDto>> atomizadores() {
        return ResponseEntity.ok(pedidoCompraService.listarAtomizadores());
    }

    @GetMapping("/atomizadores/movimientos")
    @Operation(summary = "Consultar todos los movimientos de atomizadores",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<com.myf.inventory.entity.MovimientoAtomizador>> movimientosAtomizadores() {
        return ResponseEntity.ok(pedidoCompraService.movimientosAtomizadores());
    }

    @GetMapping("/pedidos")
    @Operation(summary = "Consultar pedidos de compra", description = "Devuelve el historial reciente y sus costos.")
    public ResponseEntity<List<PedidoCompraResponse>> pedidos() {
        return ResponseEntity.ok(pedidoCompraService.listarPedidos());
    }

    @PostMapping("/pedidos")
    @Operation(summary = "Registrar y recibir un pedido de compra")
    public ResponseEntity<?> registrarPedido(
            @Valid @RequestBody PedidoCompraRequest request,
            @RequestHeader("X-User-Id") Long usuarioId) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(pedidoCompraService.registrar(request, usuarioId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/publico/disponibilidad")
    @Operation(summary = "Consultar disponibilidad de catálogo",
            description = "Devuelve únicamente cantidades de stock necesarias para mostrar presentaciones disponibles.")
    public ResponseEntity<List<DisponibilidadPublicaDto>> disponibilidadPublica() {
        return ResponseEntity.ok(service.disponibilidadPublica());
    }

    @GetMapping("/movimientos")
    @Operation(summary = "Consultar movimientos de inventario", description = "Lista los últimos movimientos o filtra por producto.",
            security = @SecurityRequirement(name = "bearerAuth"))
    public Object movimientos(@RequestParam(required = false) Long productoId) {
        return productoId == null ? service.movimientos() : service.movimientos(productoId);
    }

    @GetMapping("/{productoId}")
    @Operation(summary = "Consultar stock de un producto", description = "Devuelve unidades y mililitros disponibles para decants.",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<?> get(@PathVariable Long productoId) {
        try { return ResponseEntity.ok(service.obtener(productoId)); }
        catch (Exception e) { return ResponseEntity.status(404).body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/configurar")
    @Operation(summary = "Configurar stock", description = "Establece existencias actuales. Los umbrales del backend son 2 UND y 20 ML.",
            security = @SecurityRequirement(name = "bearerAuth"),
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = "application/json",
                            examples = @ExampleObject(value = "{\"stockActual\":5,\"volumenDecantMl\":120}"))))
    public ResponseEntity<?> configurar(@PathVariable Long productoId, @Valid @RequestBody StockConfigRequest r) {
        try { return ResponseEntity.ok(service.configurar(productoId, r)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/general/ajustar")
    @Operation(summary = "Ajustar todas las existencias", description = "Actualiza botellas, decants preparados y mililitros libres; cada diferencia se registra con el motivo indicado.",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<?> ajustarGeneral(@PathVariable Long productoId, @Valid @RequestBody AjusteGeneralRequest r) {
        try { return ResponseEntity.ok(service.ajustarGeneral(productoId, r)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/decant/stock/entrada")
    @Operation(summary = "Preparar stock exacto de decants", description = "Traslada mililitros libres a unidades listas de decant de 5 o 10 ml.")
    public ResponseEntity<?> ingresarStockDecant(@PathVariable Long productoId, @Valid @RequestBody StockDecantRequest r) {
        try { return ResponseEntity.ok(service.ingresarStockDecant(productoId, r)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/decant/stock/ajuste/positivo")
    public ResponseEntity<?> ajustarStockDecantPositivo(@PathVariable Long productoId, @Valid @RequestBody StockDecantRequest r) {
        try { return ResponseEntity.ok(service.ajustarStockDecant(productoId, r, true)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/decant/stock/ajuste/negativo")
    public ResponseEntity<?> ajustarStockDecantNegativo(@PathVariable Long productoId, @Valid @RequestBody StockDecantRequest r) {
        try { return ResponseEntity.ok(service.ajustarStockDecant(productoId, r, false)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/entrada")
    @Operation(summary = "Registrar entrada de botellas", security = @SecurityRequirement(name = "bearerAuth"),
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = "application/json",
                            examples = @ExampleObject(value = "{\"cantidad\":5,\"motivo\":\"Reposición\",\"usuarioId\":1,\"referenciaVentaId\":null}"))))
    public ResponseEntity<?> entrada(@PathVariable Long productoId, @Valid @RequestBody MovimientoRequest r) {
        try { return ResponseEntity.ok(service.entrada(productoId, r)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/salida")
    @Operation(summary = "Registrar salida de botellas", description = "Descuenta unidades disponibles; falla si no hay stock suficiente.",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<?> salida(@PathVariable Long productoId, @Valid @RequestBody MovimientoRequest r) {
        try { return ResponseEntity.ok(service.salida(productoId, r)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/decant/entrada")
    @Operation(summary = "Registrar entrada de volumen para decants", security = @SecurityRequirement(name = "bearerAuth"),
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = "application/json",
                            examples = @ExampleObject(value = "{\"mililitros\":100,\"motivo\":\"Ajuste de volumen\",\"usuarioId\":1,\"referenciaVentaId\":null}"))))
    public ResponseEntity<?> entradaDecant(@PathVariable Long productoId, @Valid @RequestBody MovimientoDecantRequest r) {
        try { return ResponseEntity.ok(service.entradaDecant(productoId, r)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/decant/salida")
    @Operation(summary = "Registrar salida de volumen para decants", description = "Descuenta mililitros disponibles; falla si el volumen es insuficiente.",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<?> salidaDecant(@PathVariable Long productoId, @Valid @RequestBody MovimientoDecantRequest r) {
        try { return ResponseEntity.ok(service.salidaDecant(productoId, r)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/decant/venta")
    @Operation(summary = "Registrar venta de decants", description = "Abre automáticamente las botellas selladas necesarias si el volumen disponible no alcanza.")
    public ResponseEntity<?> salidaDecantVenta(@PathVariable Long productoId, @Valid @RequestBody VentaDecantRequest r) {
        try { return ResponseEntity.ok(service.salidaDecantVenta(productoId, r)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/ajuste/positivo")
    @Operation(summary = "Ajuste positivo de botellas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<?> ajustePositivo(@PathVariable Long productoId, @Valid @RequestBody MovimientoRequest r) {
        try { return ResponseEntity.ok(service.ajustarBotellas(productoId, r, true)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/ajuste/negativo")
    @Operation(summary = "Ajuste negativo de botellas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<?> ajusteNegativo(@PathVariable Long productoId, @Valid @RequestBody MovimientoRequest r) {
        try { return ResponseEntity.ok(service.ajustarBotellas(productoId, r, false)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/decant/ajuste/positivo")
    @Operation(summary = "Ajuste positivo de volumen", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<?> ajustePositivoMl(@PathVariable Long productoId, @Valid @RequestBody MovimientoDecantRequest r) {
        try { return ResponseEntity.ok(service.ajustarMililitros(productoId, r, true)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/decant/ajuste/negativo")
    @Operation(summary = "Ajuste negativo de volumen", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<?> ajusteNegativoMl(@PathVariable Long productoId, @Valid @RequestBody MovimientoDecantRequest r) {
        try { return ResponseEntity.ok(service.ajustarMililitros(productoId, r, false)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @PostMapping("/{productoId}/decant/abrir")
    @Operation(summary = "Abrir botella para decants", description = "Descuenta una botella cerrada y agrega sus mililitros al inventario de decants.",
            security = @SecurityRequirement(name = "bearerAuth"),
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = "application/json",
                            examples = @ExampleObject(value = "{\"mililitros\":100,\"motivo\":\"Botella abierta para decants\",\"usuarioId\":1}"))))
    public ResponseEntity<?> abrirBotellaParaDecants(@PathVariable Long productoId, @Valid @RequestBody AbrirBotellaRequest r) {
        try { return ResponseEntity.ok(service.abrirBotellaParaDecants(productoId, r)); }
        catch (Exception e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }
}
