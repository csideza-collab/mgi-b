package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Cliente;
import com.api.mgi_b.entity.OrdenServicio;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface OrdenServicioRepository extends JpaRepository<OrdenServicio, Long> {
    List<OrdenServicio> findAllByOrderByFechaProgramadaInicioDesc();
    List<OrdenServicio> findByEstadoEjecucionInAndFechaProgramadaFinBetween(
            List<OrdenServicio.EstadoEjecucion> estados, LocalDate inicio, LocalDate fin);
    List<OrdenServicio> findByClienteOrderByFechaProgramadaInicioDesc(Cliente cliente);
}
