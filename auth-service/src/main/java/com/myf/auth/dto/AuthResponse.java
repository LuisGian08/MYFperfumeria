package com.myf.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record AuthResponse(
        @Schema(description = "Token JWT", example = "eyJhbGciOiJIUzI1NiJ9...") String token,
        Long id,
        String usuario,
        String nombre,
        String apellido,
        String dni,
        String correo,
        String telefono,
        String direccion,
        List<String> roles
) {}
