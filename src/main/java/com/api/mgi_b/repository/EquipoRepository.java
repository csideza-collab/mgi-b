package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Equipo;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EquipoRepository extends JpaRepository<Equipo, Long> {
    List<Equipo> findByEstadoTrue();
    List<Equipo> findByEstadoOperativoAndEstadoTrue(Equipo.EstadoOperativo estadoOperativo);
}
