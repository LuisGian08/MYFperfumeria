package com.myf.auth.config;

import com.myf.auth.entity.Rol;
import com.myf.auth.entity.Usuario;
import com.myf.auth.repository.RolRepository;
import com.myf.auth.repository.UsuarioRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration
public class DataInitializer {
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    @Bean
    CommandLineRunner seedRolesAndAdmin(UsuarioRepository users, RolRepository roles, PasswordEncoder encoder,
                                        @Value("${myf.bootstrap.admin1-password:}") String admin1Password) {
        return args -> {
            Rol adminRole = role(roles, "ADMIN", "Administrador del sistema");
            role(roles, "CLIENTE", "Cliente de la tienda");

            seedAdmin(users, encoder, adminRole, "admin", "Administrador", "00000000",
                    "admin@myf.local", "Admin123*");
            if (admin1Password.isBlank()) {
                log.warn("ADMIN1 was not initialized because ADMIN1_PASSWORD is not configured.");
            } else {
                if (admin1Password.length() < 8 || admin1Password.length() > 72) {
                    throw new IllegalStateException("ADMIN1_PASSWORD must contain between 8 and 72 characters.");
                }
                users.findByUsuarioIgnoreCase("ADMIN1")
                        .filter(existing -> existing.getRoles().stream()
                                .noneMatch(existingRole -> "ADMIN".equalsIgnoreCase(existingRole.getNombre())))
                        .ifPresent(existing -> {
                            throw new IllegalStateException("ADMIN1 already belongs to a non-administrator account.");
                        });
                seedAdmin(users, encoder, adminRole, "ADMIN1", "Administrador", "00000001",
                        "admin1@myf.local", admin1Password);
            }
        };
    }

    private void seedAdmin(UsuarioRepository users, PasswordEncoder encoder, Rol adminRole,
                           String username, String firstName, String dni, String email, String password) {
        Usuario admin = users.findByUsuarioIgnoreCase(username).orElseGet(() -> {
            Usuario user = new Usuario();
            user.setNombre(firstName);
            user.setApellido("MYF");
            user.setDni(dni);
            user.setCorreo(email);
            user.setUsuario(username);
            user.setPasswordHash(encoder.encode(password));
            return user;
        });
        admin.getRoles().add(adminRole);
        users.save(admin);
    }

    private Rol role(RolRepository roles, String name, String description) {
        return roles.findByNombreIgnoreCase(name).orElseGet(() -> {
            Rol role = new Rol();
            role.setNombre(name);
            role.setDescripcion(description);
            return roles.save(role);
        });
    }
}
