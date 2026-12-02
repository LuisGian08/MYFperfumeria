package com.myf.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CambiarContrasenaRequest(
        @NotBlank @Size(max = 72) String passwordActual,
        @NotBlank @Size(min = 8, max = 72) String passwordNueva,
        @NotBlank @Size(min = 8, max = 72) String confirmarPassword
) {}
