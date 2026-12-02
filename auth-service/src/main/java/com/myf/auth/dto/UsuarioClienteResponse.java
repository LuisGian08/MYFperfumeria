package com.myf.auth.dto;

import java.util.List;

public record UsuarioClienteResponse(Long id, String nombre, String apellido, String dni, String correo,
        String telefono, String direccion, String usuario, List<String> roles) {}
