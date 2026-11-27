package com.myf.auth.controller;

import com.myf.auth.dto.AuthResponse;
import com.myf.auth.dto.LoginRequest;
import com.myf.auth.dto.RegisterRequest;
import com.myf.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticación", description = "Registro de clientes e inicio de sesión por rol.")
public class AuthController {
    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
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

    private ResponseEntity<?> login(LoginRequest request, String role) {
        try {
            return ResponseEntity.ok(service.login(request, role));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        }
    }
}
