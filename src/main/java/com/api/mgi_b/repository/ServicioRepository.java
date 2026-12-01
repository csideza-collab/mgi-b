package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Servicio;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ServicioRepository extends JpaRepository<Servicio, Long> {
    List<Servicio> findByEstadoTrue();
}
