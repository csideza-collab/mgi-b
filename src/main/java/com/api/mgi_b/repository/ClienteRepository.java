package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Cliente;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {
    Optional<Cliente> findByNumeroDocumento(String numeroDocumento);
    Optional<Cliente> findByCorreo(String correo);
    boolean existsByNumeroDocumento(String numeroDocumento);
    List<Cliente> findByRazonSocialNombreContainingIgnoreCaseAndEstadoTrue(String nombre);
}
