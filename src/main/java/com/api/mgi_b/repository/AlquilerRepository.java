package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Alquiler;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface AlquilerRepository extends JpaRepository<Alquiler, Long> {
    List<Alquiler> findAllByOrderByFechaInicioDesc();
    List<Alquiler> findByClienteIdClienteOrderByFechaInicioDesc(Long idCliente);
    List<Alquiler> findByEstadoAlquilerAndFechaFinProgramadaBetween(
            Alquiler.EstadoAlquiler estado, LocalDate inicio, LocalDate fin);
}
