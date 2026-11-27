package com.myf.auth.service;

import com.myf.auth.dto.AuthResponse;
import com.myf.auth.dto.RegisterRequest;
import com.myf.auth.entity.Rol;
import com.myf.auth.entity.Usuario;
import com.myf.auth.repository.RolRepository;
import com.myf.auth.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock private UsuarioRepository repository;
    @Mock private RolRepository roles;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(repository, roles, passwordEncoder, jwtService);
    }

    @Test
    void registerCreatesClientWithEncodedPasswordAndRole() {
        RegisterRequest request = new RegisterRequest("Ana", "Perez", "12345678", "ANA@example.com", null, "ana123", "clave-segura");
        when(repository.existsByUsuarioIgnoreCase("ana123")).thenReturn(false);
        when(repository.existsByCorreoIgnoreCase("ana@example.com")).thenReturn(false);
        when(repository.existsByDni("12345678")).thenReturn(false);
        Rol clientRole = new Rol();
        clientRole.setNombre("CLIENTE");
        when(roles.findByNombreIgnoreCase("CLIENTE")).thenReturn(Optional.of(clientRole));
        when(passwordEncoder.encode(request.password())).thenReturn("hash-seguro");
        when(repository.save(any(Usuario.class))).thenAnswer(invocation -> {
            Usuario user = invocation.getArgument(0);
            user.setId(42L);
            return user;
        });
        when(jwtService.create(any(Usuario.class))).thenReturn("jwt-de-prueba");

        AuthResponse response = service.registerClient(request);

        assertThat(response.token()).isEqualTo("jwt-de-prueba");
        assertThat(response.id()).isEqualTo(42L);
        assertThat(response.usuario()).isEqualTo("ana123");
        assertThat(response.correo()).isEqualTo("ana@example.com");
        assertThat(response.nombre()).isEqualTo("Ana");
        assertThat(response.roles()).containsExactly("CLIENTE");

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("hash-seguro");
        assertThat(captor.getValue().getDni()).isEqualTo("12345678");
        verify(passwordEncoder).encode(request.password());
        verify(jwtService).create(captor.getValue());
    }

    @Test
    void lookupByDniReturnsRegisteredClientsButNotAdministrators() {
        Usuario client = new Usuario();
        client.setId(42L);
        client.setNombre("Ana");
        client.setApellido("Pérez");
        client.setDni("12345678");
        client.setCorreo("ana@example.com");
        Rol clientRole = new Rol();
        clientRole.setNombre("CLIENTE");
        client.getRoles().add(clientRole);
        when(repository.findByDni("12345678")).thenReturn(Optional.of(client));

        var response = service.clientePorDni("12345678").orElseThrow();
        assertThat(response.id()).isEqualTo(42L);
        assertThat(response.nombre()).isEqualTo("Ana");
        assertThat(response.apellido()).isEqualTo("Pérez");
        assertThat(response.dni()).isEqualTo("12345678");
        assertThat(response.correo()).isEqualTo("ana@example.com");

        client.getRoles().clear();
        Rol adminRole = new Rol();
        adminRole.setNombre("ADMIN");
        client.getRoles().add(adminRole);
        assertThat(service.clientePorDni("12345678")).isEmpty();
    }
}
