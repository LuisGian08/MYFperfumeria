package com.myf.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @Schema(description = "Nombre de usuario o correo", example = "admin")
        @NotBlank @Size(max = 150) String usuario,
        @Schema(description = "Contraseña", example = "Admin123*")
        @NotBlank @Size(max = 72) String password
) {}
