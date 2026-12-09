package com.myf.auth.service;

import com.myf.auth.dto.AuthResponse;
import com.myf.auth.dto.ActualizarPerfilRequest;
import com.myf.auth.dto.CambiarContrasenaRequest;
import com.myf.auth.dto.LoginRequest;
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
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
        RegisterRequest request = new RegisterRequest("Ana", "Perez", "12345678", "ANA@example.com", "987654321", null, "ana123", "clave-segura");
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
        assertThat(response.telefono()).isEqualTo("987654321");
        assertThat(response.nombre()).isEqualTo("Ana");
        assertThat(response.roles()).containsExactly("CLIENTE");

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("hash-seguro");
        assertThat(captor.getValue().getDni()).isEqualTo("12345678");
        assertThat(captor.getValue().getTelefono()).isEqualTo("987654321");
        verify(passwordEncoder).encode(request.password());
        verify(jwtService).create(captor.getValue());
    }

    @Test
    void registerRejectsPhoneAlreadyUsedByAnotherAccount() {
        RegisterRequest request = new RegisterRequest("Ana", "Perez", "12345678", "ana@example.com",
                "987654321", null, "ana123", "clave-segura");
        when(repository.existsByTelefono("987654321")).thenReturn(true);

        assertThatThrownBy(() -> service.registerClient(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El teléfono ya está registrado");

        verify(repository, never()).save(any(Usuario.class));
    }

    @Test
    void lookupByDniReturnsRegisteredClientsButNotAdministrators() {
        Usuario client = new Usuario();
        client.setId(42L);
        client.setNombre("Ana");
        client.setApellido("Pérez");
        client.setDni("12345678");
        client.setCorreo("ana@example.com");
        client.setTelefono("987654321");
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
        assertThat(response.telefono()).isEqualTo("987654321");

        client.getRoles().clear();
        Rol adminRole = new Rol();
        adminRole.setNombre("ADMIN");
        client.getRoles().add(adminRole);
        assertThat(service.clientePorDni("12345678")).isEmpty();
    }

    @Test
    void updateClientProfileValidatesPasswordAndPersistsNormalizedData() {
        Usuario client = clientAccount();
        when(repository.findById(42L)).thenReturn(Optional.of(client));
        when(passwordEncoder.matches("clave-actual", "hash-actual")).thenReturn(true);
        when(repository.save(client)).thenReturn(client);
        when(jwtService.create(client)).thenReturn("jwt-renovado");

        AuthResponse response = service.actualizarPerfil(42L, new ActualizarPerfilRequest(
                " Ana ", " Perez ", "12345678", " ANA@example.com ", "987654321",
                " Avenida Lima 123 ", "ana_nueva", "clave-actual"));

        assertThat(client.getNombre()).isEqualTo("Ana");
        assertThat(client.getApellido()).isEqualTo("Perez");
        assertThat(client.getCorreo()).isEqualTo("ana@example.com");
        assertThat(client.getDireccion()).isEqualTo("Avenida Lima 123");
        assertThat(client.getUsuario()).isEqualTo("ana_nueva");
        assertThat(response.token()).isEqualTo("jwt-renovado");
        verify(repository).save(client);
    }

    @Test
    void updateClientProfileRejectsPhoneUsedByAnotherAccount() {
        Usuario client = clientAccount();
        when(repository.findById(42L)).thenReturn(Optional.of(client));
        when(passwordEncoder.matches("clave-actual", "hash-actual")).thenReturn(true);
        when(repository.existsByTelefonoAndIdNot("912345678", 42L)).thenReturn(true);

        assertThatThrownBy(() -> service.actualizarPerfil(42L, new ActualizarPerfilRequest(
                "Ana", "Perez", "12345678", "ana@example.com", "912345678", null,
                "ana123", "clave-actual")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El teléfono ya está registrado");

        verify(repository, never()).save(any(Usuario.class));
    }

    @Test
    void updateClientProfileRejectsIncorrectPasswordWithoutSaving() {
        Usuario client = clientAccount();
        when(repository.findById(42L)).thenReturn(Optional.of(client));
        when(passwordEncoder.matches("incorrecta", "hash-actual")).thenReturn(false);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.actualizarPerfil(42L,
                        new ActualizarPerfilRequest("Ana", "Perez", "12345678", "ana@example.com",
                                "987654321", null, "ana123", "incorrecta")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("La contraseña actual no es correcta");

        verify(repository, never()).save(any(Usuario.class));
    }

    @Test
    void changePasswordRequiresCorrectCurrentAndMatchingNewPassword() {
        Usuario client = clientAccount();
        when(repository.findById(42L)).thenReturn(Optional.of(client));
        when(passwordEncoder.matches("clave-actual", "hash-actual")).thenReturn(true);
        when(passwordEncoder.matches("clave-nueva", "hash-actual")).thenReturn(false);
        when(passwordEncoder.encode("clave-nueva")).thenReturn("hash-nuevo");
        when(repository.save(client)).thenReturn(client);

        service.cambiarContrasena(42L,
                new CambiarContrasenaRequest("clave-actual", "clave-nueva", "clave-nueva"));

        assertThat(client.getPasswordHash()).isEqualTo("hash-nuevo");
        verify(passwordEncoder).encode("clave-nueva");
        verify(repository).save(client);
    }

    @Test
    void changePasswordRejectsMismatchAndWrongCurrentPassword() {
        Usuario client = clientAccount();
        when(repository.findById(42L)).thenReturn(Optional.of(client));
        when(passwordEncoder.matches("clave-actual", "hash-actual")).thenReturn(true);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.cambiarContrasena(42L,
                        new CambiarContrasenaRequest("clave-actual", "clave-nueva", "otra-clave")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("La nueva contraseña y su confirmación no coinciden");
        verify(repository, never()).save(any(Usuario.class));
    }

    @Test
    void clientAccountIsLockedForAnHourAfterFourthIncorrectPassword() {
        Usuario client = clientAccount();
        when(repository.findForAuthenticationByUsuario("ana123")).thenReturn(Optional.of(client));
        when(passwordEncoder.matches("incorrecta", "hash-actual")).thenReturn(false);
        when(repository.save(client)).thenReturn(client);

        for (int attempt = 1; attempt <= 3; attempt++) {
            assertThatThrownBy(() -> service.login(new LoginRequest("ana123", "incorrecta"), "CLIENTE"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Usuario o contraseña incorrectos");
            assertThat(client.getFailedLoginAttempts()).isEqualTo(attempt);
        }

        Instant beforeLock = Instant.now();
        assertThatThrownBy(() -> service.login(new LoginRequest("ana123", "incorrecta"), "CLIENTE"))
                .isInstanceOf(CuentaBloqueadaException.class)
                .hasMessageContaining("1 hora");

        assertThat(client.getFailedLoginAttempts()).isEqualTo(4);
        assertThat(client.getLockedUntil()).isAfterOrEqualTo(beforeLock.plusSeconds(3599))
                .isBeforeOrEqualTo(beforeLock.plusSeconds(3601));
        verify(repository, times(4)).save(client);
    }

    @Test
    void adminAccountIsLockedForOneDayAfterFourthIncorrectPassword() {
        Usuario admin = new Usuario();
        admin.setUsuario("ADMIN1");
        admin.setPasswordHash("hash-admin");
        Rol adminRole = new Rol();
        adminRole.setNombre("ADMIN");
        admin.getRoles().add(adminRole);
        when(repository.findForAuthenticationByUsuario("ADMIN1")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("incorrecta", "hash-admin")).thenReturn(false);
        when(repository.save(admin)).thenReturn(admin);

        for (int attempt = 0; attempt < 3; attempt++) {
            assertThatThrownBy(() -> service.login(new LoginRequest("ADMIN1", "incorrecta"), "ADMIN"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        Instant beforeLock = Instant.now();
        assertThatThrownBy(() -> service.login(new LoginRequest("ADMIN1", "incorrecta"), "ADMIN"))
                .isInstanceOf(CuentaBloqueadaException.class)
                .hasMessageContaining("24 horas");

        assertThat(admin.getLockedUntil()).isAfterOrEqualTo(beforeLock.plusSeconds(86399))
                .isBeforeOrEqualTo(beforeLock.plusSeconds(86401));
    }

    @Test
    void successfulLoginClearsFailedAttempts() {
        Usuario client = clientAccount();
        client.setFailedLoginAttempts(2);
        when(repository.findForAuthenticationByUsuario("ana123")).thenReturn(Optional.of(client));
        when(passwordEncoder.matches("clave-correcta", "hash-actual")).thenReturn(true);
        when(repository.save(client)).thenReturn(client);
        when(jwtService.create(client)).thenReturn("jwt-de-prueba");

        service.login(new LoginRequest("ana123", "clave-correcta"), "CLIENTE");

        assertThat(client.getFailedLoginAttempts()).isZero();
        assertThat(client.getLockedUntil()).isNull();
        verify(repository).save(client);
    }

    @Test
    void adminCanChangeOwnPasswordAfterConfirmingCurrentPassword() {
        Usuario admin = new Usuario();
        admin.setId(42L);
        admin.setPasswordHash("hash-actual");
        Rol adminRole = new Rol();
        adminRole.setNombre("ADMIN");
        admin.getRoles().add(adminRole);
        when(repository.findById(42L)).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("clave-actual", "hash-actual")).thenReturn(true);
        when(passwordEncoder.matches("clave-nueva", "hash-actual")).thenReturn(false);
        when(passwordEncoder.encode("clave-nueva")).thenReturn("hash-nuevo");
        when(repository.save(admin)).thenReturn(admin);

        service.cambiarContrasenaAdmin(42L,
                new CambiarContrasenaRequest("clave-actual", "clave-nueva", "clave-nueva"));

        assertThat(admin.getPasswordHash()).isEqualTo("hash-nuevo");
        verify(repository).save(admin);
    }

    private Usuario clientAccount() {
        Usuario client = new Usuario();
        client.setId(42L);
        client.setNombre("Ana");
        client.setApellido("Perez");
        client.setDni("12345678");
        client.setCorreo("ana@example.com");
        client.setTelefono("987654321");
        client.setUsuario("ana123");
        client.setPasswordHash("hash-actual");
        Rol clientRole = new Rol();
        clientRole.setNombre("CLIENTE");
        client.getRoles().add(clientRole);
        return client;
    }
}
