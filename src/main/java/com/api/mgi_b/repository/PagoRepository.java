package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Pago;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;

public interface PagoRepository extends JpaRepository<Pago, Long> {
    List<Pago> findByVentaIdVentaOrderByFechaAbonoDesc(Long idVenta);
    List<Pago> findByAlquilerIdAlquilerOrderByFechaAbonoDesc(Long idAlquiler);
    List<Pago> findByFechaAbonoBetweenAndEstado(
            LocalDateTime inicio, LocalDateTime fin, Pago.EstadoRegistroPago estado);
}
