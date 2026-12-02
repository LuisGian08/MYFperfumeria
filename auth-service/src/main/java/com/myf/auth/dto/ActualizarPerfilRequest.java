package com.myf.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ActualizarPerfilRequest(
        @NotBlank @Size(max = 100) String nombre,
        @NotBlank @Size(max = 100) String apellido,
        @NotBlank @Pattern(regexp = "^[0-9]{8}$", message = "El DNI debe tener exactamente 8 dígitos") String dni,
        @NotBlank @Email @Size(max = 150) String correo,
        @NotBlank @Pattern(regexp = "^[0-9]{9}$", message = "El teléfono debe tener exactamente 9 dígitos") String telefono,
        @Size(max = 500) String direccion,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{4,32}$", message = "El usuario debe tener de 4 a 32 caracteres alfanuméricos, punto, guion o guion bajo") String usuario,
        @NotBlank @Size(max = 72) String passwordConfirmacion
) {}
