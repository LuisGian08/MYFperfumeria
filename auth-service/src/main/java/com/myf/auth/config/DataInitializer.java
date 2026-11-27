package com.myf.auth.config;

import com.myf.auth.entity.Rol;
import com.myf.auth.entity.Usuario;
import com.myf.auth.repository.RolRepository;
import com.myf.auth.repository.UsuarioRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DataInitializer {
    @Bean
    CommandLineRunner seedRolesAndAdmin(UsuarioRepository users, RolRepository roles, PasswordEncoder encoder) {
        return args -> {
            Rol adminRole = role(roles, "ADMIN", "Administrador del sistema");
            role(roles, "CLIENTE", "Cliente de la tienda");

            String adminUsername = "admin";
            Usuario admin = users.findByUsuarioIgnoreCase(adminUsername).orElseGet(() -> {
                Usuario user = new Usuario();
                user.setNombre("Administrador");
                user.setApellido("MYF");
                user.setDni("00000000");
                user.setCorreo("admin@myf.local");
                user.setUsuario(adminUsername);
                user.setPasswordHash(encoder.encode("Admin123*"));
                return user;
            });
            admin.getRoles().add(adminRole);
            users.save(admin);
        };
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
