package com.myf.auth.controller;

import com.myf.auth.dto.UsuarioClienteResponse;
import com.myf.auth.dto.ActualizarPerfilRequest;
import com.myf.auth.dto.CambiarContrasenaRequest;
import com.myf.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/clientes")
public class ClienteController {
    private final AuthService service;
    public ClienteController(AuthService service){this.service=service;}

    @GetMapping("/mi-perfil")
    @Operation(summary="Consultar el perfil del cliente autenticado", security=@SecurityRequirement(name="bearerAuth"))
    public ResponseEntity<?> miPerfil(@RequestHeader("X-User-Id") Long userId,
                                      @RequestHeader("X-User-Role") String role) {
        if (!isClient(role)) return forbidden();
        try {
            return ResponseEntity.ok(service.perfilCliente(userId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/mi-perfil")
    @Operation(summary="Actualizar los datos del cliente con confirmación de contraseña", security=@SecurityRequirement(name="bearerAuth"))
    public ResponseEntity<?> actualizarMiPerfil(@RequestHeader("X-User-Id") Long userId,
                                                @RequestHeader("X-User-Role") String role,
                                                @Valid @RequestBody ActualizarPerfilRequest request) {
        if (!isClient(role)) return forbidden();
        try {
            return ResponseEntity.ok(service.actualizarPerfil(userId, request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/mi-perfil/contrasena")
    @Operation(summary="Cambiar contraseña del cliente autenticado", security=@SecurityRequirement(name="bearerAuth"))
    public ResponseEntity<?> cambiarContrasena(@RequestHeader("X-User-Id") Long userId,
                                               @RequestHeader("X-User-Role") String role,
                                               @Valid @RequestBody CambiarContrasenaRequest request) {
        if (!isClient(role)) return forbidden();
        try {
            service.cambiarContrasena(userId, request);
            return ResponseEntity.ok(Map.of("mensaje", "Contraseña actualizada correctamente"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping
    @Operation(summary="Listar cuentas de clientes", security=@SecurityRequirement(name="bearerAuth"))
    public List<UsuarioClienteResponse> listar(){return service.clientes();}

    @GetMapping("/dni/{dni}")
    @Operation(summary="Buscar cliente por DNI", security=@SecurityRequirement(name="bearerAuth"))
    public ResponseEntity<UsuarioClienteResponse> buscarPorDni(@PathVariable String dni) {
        if (!dni.matches("\\d{8}")) {
            return ResponseEntity.badRequest().build();
        }
        var client = service.clientePorDni(dni);
        if (client.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(client.get());
    }

    private boolean isClient(String role) {
        return "CLIENTE".equalsIgnoreCase(role);
    }

    private ResponseEntity<Map<String, String>> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Se requiere una cuenta de cliente"));
    }
}
