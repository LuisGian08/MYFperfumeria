package com.myf.auth.controller;

import com.myf.auth.dto.AuthResponse;
import com.myf.auth.dto.LoginRequest;
import com.myf.auth.dto.RegisterRequest;
import com.myf.auth.dto.CambiarContrasenaRequest;
import com.myf.auth.dto.SolicitarRecuperacionRequest;
import com.myf.auth.dto.RestablecerContrasenaRequest;
import com.myf.auth.dto.ValidarCodigoRecuperacionRequest;
import com.myf.auth.service.CuentaBloqueadaException;
import com.myf.auth.service.AuthService;
import com.myf.auth.service.PasswordResetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticación", description = "Registro de clientes e inicio de sesión por rol.")
public class AuthController {
    private final AuthService service;
    private final PasswordResetService passwordResetService;

    public AuthController(AuthService service, PasswordResetService passwordResetService) {
        this.service = service;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/recuperar-contrasena")
    @Operation(summary = "Solicitar un código para recuperar la contraseña")
    public ResponseEntity<?> solicitarRecuperacion(@Valid @RequestBody SolicitarRecuperacionRequest request) {
        passwordResetService.solicitarCodigo(request.correo());
        return ResponseEntity.accepted().body(Map.of("mensaje",
                "Si existe una cuenta con ese correo, recibirás un código de recuperación."));
    }

    @PostMapping("/validar-codigo")
    @Operation(summary = "Validar un código de recuperación antes de cambiar la contraseña")
    public ResponseEntity<?> validarCodigo(@Valid @RequestBody ValidarCodigoRecuperacionRequest request) {
        try {
            passwordResetService.validarCodigo(request.correo(), request.codigo());
            return ResponseEntity.ok(Map.of("mensaje", "El código es válido."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/restablecer-contrasena")
    @Operation(summary = "Cambiar la contraseña con un código de recuperación")
    public ResponseEntity<?> restablecerContrasena(@Valid @RequestBody RestablecerContrasenaRequest request) {
        try {
            passwordResetService.restablecerContrasena(request.correo(), request.codigo(), request.passwordNueva());
            return ResponseEntity.ok(Map.of("mensaje", "La contraseña se actualizó correctamente."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/login/cliente")
    @Operation(summary = "Acceso de cliente para la tienda")
    public ResponseEntity<?> loginClient(@Valid @RequestBody LoginRequest request) {
        return login(request, "CLIENTE");
    }

    @PostMapping("/login/admin")
    @Operation(summary = "Acceso administrativo")
    public ResponseEntity<?> loginAdmin(@Valid @RequestBody LoginRequest request) {
        return login(request, "ADMIN");
    }

    @PostMapping("/register/cliente")
    @Operation(summary = "Registrar una cuenta de cliente")
    public ResponseEntity<?> registerClient(@Valid @RequestBody RegisterRequest request) {
        try {
            AuthResponse response = service.registerClient(request);
            return ResponseEntity.status(201).body(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(409).body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/admin/contrasena")
    @Operation(summary = "Cambiar la contraseña del administrador autenticado")
    public ResponseEntity<?> cambiarContrasenaAdmin(@RequestHeader("X-User-Id") Long userId,
                                                    @RequestHeader("X-User-Role") String role,
                                                    @Valid @RequestBody CambiarContrasenaRequest request) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Se requiere una cuenta administrativa"));
        }
        try {
            service.cambiarContrasenaAdmin(userId, request);
            return ResponseEntity.ok(Map.of("mensaje", "Contraseña actualizada correctamente"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private ResponseEntity<?> login(LoginRequest request, String role) {
        try {
            return ResponseEntity.ok(service.login(request, role));
        } catch (CuentaBloqueadaException e) {
            return ResponseEntity.status(HttpStatus.LOCKED).body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        }
    }
}
