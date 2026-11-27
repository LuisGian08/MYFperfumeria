package com.myf.auth.controller;

import com.myf.auth.dto.UsuarioClienteResponse;
import com.myf.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/clientes")
public class ClienteController {
    private final AuthService service;
    public ClienteController(AuthService service){this.service=service;}
    @GetMapping
    @Operation(summary="Listar cuentas de clientes", security=@SecurityRequirement(name="bearerAuth"))
    public List<UsuarioClienteResponse> listar(){return service.clientes();}
}
