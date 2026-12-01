package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Cotizacion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface CotizacionRepository extends JpaRepository<Cotizacion, Long> {
    List<Cotizacion> findAllByOrderByFechaEmisionDesc();
    List<Cotizacion> findByEstadoAndFechaVencimientoBetween(
            Cotizacion.EstadoCotizacion estado, LocalDate inicio, LocalDate fin);
}
