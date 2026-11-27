package com.myf.auth.repository;
import com.myf.auth.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface UsuarioRepository extends JpaRepository<Usuario,Long> {
    Optional<Usuario> findByUsuarioIgnoreCase(String usuario);
    Optional<Usuario> findByCorreoIgnoreCase(String correo);
    Optional<Usuario> findByDni(String dni);
    boolean existsByUsuarioIgnoreCase(String usuario);
    boolean existsByCorreoIgnoreCase(String correo);
    boolean existsByDni(String dni);
}
