package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByCorreoAndEstadoTrue(String correo);
    Optional<Usuario> findByTokenRecuperacion(String tokenRecuperacion);
    boolean existsByCorreo(String correo);

    Optional<Object> findByCorreo(String correo);
}