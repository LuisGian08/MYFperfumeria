package com.myf.auth.service;

import com.myf.auth.dto.AuthResponse;
import com.myf.auth.dto.ActualizarPerfilRequest;
import com.myf.auth.dto.CambiarContrasenaRequest;
import com.myf.auth.dto.LoginRequest;
import com.myf.auth.dto.RegisterRequest;
import com.myf.auth.dto.UsuarioClienteResponse;
import com.myf.auth.entity.Rol;
import com.myf.auth.entity.Usuario;
import com.myf.auth.repository.RolRepository;
import com.myf.auth.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class AuthService {
    private final UsuarioRepository users;
    private final RolRepository roles;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UsuarioRepository users, RolRepository roles, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.roles = roles;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request, String requiredRole) {
        String login = request.usuario().trim();
        Usuario user = users.findByUsuarioIgnoreCase(login)
                .or(() -> users.findByCorreoIgnoreCase(login.toLowerCase(Locale.ROOT)))
                .orElseThrow(() -> new IllegalArgumentException("Usuario o contraseña incorrectos"));

        boolean hasRole = user.getRoles().stream()
                .anyMatch(role -> requiredRole.equalsIgnoreCase(role.getNombre()));
        if (!hasRole || !encoder.matches(request.password(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Usuario o contraseña incorrectos");
        }

        return response(user);
    }

    @Transactional
    public AuthResponse registerClient(RegisterRequest request) {
        String username = request.usuario().trim();
        String email = request.correo().trim().toLowerCase(Locale.ROOT);
        String dni = request.dni().trim();
        if (users.existsByUsuarioIgnoreCase(username)) throw new IllegalArgumentException("El usuario ya está registrado");
        if (users.existsByCorreoIgnoreCase(email)) throw new IllegalArgumentException("El correo ya está registrado");
        if (users.existsByDni(dni)) throw new IllegalArgumentException("El DNI ya está registrado");

        Rol clientRole = roles.findByNombreIgnoreCase("CLIENTE")
                .orElseThrow(() -> new IllegalStateException("No está configurado el rol CLIENTE"));
        Usuario user = new Usuario();
        user.setNombre(request.nombre().trim());
        user.setApellido(request.apellido().trim());
        user.setDni(dni);
        user.setCorreo(email);
        user.setTelefono(request.telefono().trim());
        user.setDireccion(request.direccion() == null || request.direccion().isBlank() ? null : request.direccion().trim());
        user.setUsuario(username);
        user.setPasswordHash(encoder.encode(request.password()));
        user.getRoles().add(clientRole);
        return response(users.save(user));
    }

    private AuthResponse response(Usuario user) {
        return new AuthResponse(
                jwt.create(user), user.getId(), user.getUsuario(), user.getNombre(), user.getApellido(),
                user.getDni(), user.getCorreo(), user.getTelefono(), user.getDireccion(), user.getRoles().stream().map(Rol::getNombre).sorted().toList());
    }

    @Transactional(readOnly = true)
    public List<UsuarioClienteResponse> clientes() {
        return users.findAll().stream()
                .filter(user -> user.getRoles().stream().anyMatch(role -> "CLIENTE".equalsIgnoreCase(role.getNombre())))
                .map(this::clienteResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<UsuarioClienteResponse> clientePorDni(String dni) {
        return users.findByDni(dni)
                .filter(user -> user.getRoles().stream().anyMatch(role -> "CLIENTE".equalsIgnoreCase(role.getNombre())))
                .map(this::clienteResponse);
    }

    @Transactional(readOnly = true)
    public UsuarioClienteResponse perfilCliente(Long userId) {
        return clienteResponse(cliente(userId));
    }

    @Transactional
    public AuthResponse actualizarPerfil(Long userId, ActualizarPerfilRequest request) {
        Usuario user = cliente(userId);
        if (!encoder.matches(request.passwordConfirmacion(), user.getPasswordHash())) {
            throw new IllegalArgumentException("La contraseña actual no es correcta");
        }

        String username = request.usuario().trim();
        String email = request.correo().trim().toLowerCase(Locale.ROOT);
        String dni = request.dni().trim();
        if (users.findByUsuarioIgnoreCase(username).filter(existing -> !Objects.equals(existing.getId(), userId)).isPresent()) {
            throw new IllegalArgumentException("El usuario ya está registrado");
        }
        if (users.findByCorreoIgnoreCase(email).filter(existing -> !Objects.equals(existing.getId(), userId)).isPresent()) {
            throw new IllegalArgumentException("El correo ya está registrado");
        }
        if (users.findByDni(dni).filter(existing -> !Objects.equals(existing.getId(), userId)).isPresent()) {
            throw new IllegalArgumentException("El DNI ya está registrado");
        }

        user.setNombre(request.nombre().trim());
        user.setApellido(request.apellido().trim());
        user.setDni(dni);
        user.setCorreo(email);
        user.setTelefono(request.telefono().trim());
        user.setDireccion(request.direccion() == null || request.direccion().isBlank() ? null : request.direccion().trim());
        user.setUsuario(username);
        return response(users.save(user));
    }

    @Transactional
    public void cambiarContrasena(Long userId, CambiarContrasenaRequest request) {
        Usuario user = cliente(userId);
        if (!encoder.matches(request.passwordActual(), user.getPasswordHash())) {
            throw new IllegalArgumentException("La contraseña actual no es correcta");
        }
        if (!request.passwordNueva().equals(request.confirmarPassword())) {
            throw new IllegalArgumentException("La nueva contraseña y su confirmación no coinciden");
        }
        if (encoder.matches(request.passwordNueva(), user.getPasswordHash())) {
            throw new IllegalArgumentException("La nueva contraseña debe ser diferente a la actual");
        }
        user.setPasswordHash(encoder.encode(request.passwordNueva()));
        users.save(user);
    }

    private Usuario cliente(Long userId) {
        return users.findById(userId)
                .filter(user -> user.getRoles().stream().anyMatch(role -> "CLIENTE".equalsIgnoreCase(role.getNombre())))
                .orElseThrow(() -> new IllegalArgumentException("No se encontró la cuenta de cliente"));
    }

    private UsuarioClienteResponse clienteResponse(Usuario user) {
        return new UsuarioClienteResponse(user.getId(), user.getNombre(), user.getApellido(), user.getDni(),
                user.getCorreo(), user.getTelefono(), user.getDireccion(), user.getUsuario(),
                user.getRoles().stream().map(Rol::getNombre).sorted().toList());
    }
}
