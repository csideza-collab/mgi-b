package com.api.mgi_b.repository;

import com.api.mgi_b.entity.MovimientoInventario;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MovimientoInventarioRepository extends JpaRepository<MovimientoInventario, Long> {
    List<MovimientoInventario> findByProductoIdProductoOrderByFechaMovimientoDesc(Long idProducto);
}
