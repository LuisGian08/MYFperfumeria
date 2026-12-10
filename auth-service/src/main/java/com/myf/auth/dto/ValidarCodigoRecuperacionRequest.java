package com.myf.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ValidarCodigoRecuperacionRequest(
        @NotBlank @Email @Size(max = 150) String correo,
        @NotBlank @Pattern(regexp = "[0-9]{6}") String codigo
) {}
