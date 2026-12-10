package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Cliente;
import com.api.mgi_b.entity.Solicitud;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SolicitudRepository extends JpaRepository<Solicitud, Long> {
    List<Solicitud> findAllByOrderByFechaSolicitudDesc();
    List<Solicitud> findByClienteOrderByFechaSolicitudDesc(Cliente cliente);
}
