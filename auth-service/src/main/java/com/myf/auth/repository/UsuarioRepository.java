package com.myf.auth.repository;
import com.myf.auth.entity.Usuario;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
public interface UsuarioRepository extends JpaRepository<Usuario,Long> {
    Optional<Usuario> findByUsuarioIgnoreCase(String usuario);
    Optional<Usuario> findByCorreoIgnoreCase(String correo);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where lower(u.usuario) = lower(:login)")
    Optional<Usuario> findForAuthenticationByUsuario(@Param("login") String login);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where lower(u.correo) = lower(:login)")
    Optional<Usuario> findForAuthenticationByCorreo(@Param("login") String login);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where lower(u.correo) = lower(:correo)")
    Optional<Usuario> findForPasswordRecoveryByCorreo(@Param("correo") String correo);
    Optional<Usuario> findByDni(String dni);
    boolean existsByUsuarioIgnoreCase(String usuario);
    boolean existsByCorreoIgnoreCase(String correo);
    boolean existsByDni(String dni);
    boolean existsByTelefono(String telefono);
    boolean existsByTelefonoAndIdNot(String telefono, Long id);
}
