package com.api.mgi_b.repository;

import com.api.mgi_b.entity.SeguimientoOrdenServicio;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SeguimientoOrdenServicioRepository extends JpaRepository<SeguimientoOrdenServicio, Long> {
    List<SeguimientoOrdenServicio> findByOrdenServicioIdOrdenServicioOrderByFechaRegistroAsc(Long idOrdenServicio);
}
