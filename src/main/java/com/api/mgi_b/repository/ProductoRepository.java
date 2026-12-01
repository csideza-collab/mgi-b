package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface ProductoRepository extends JpaRepository<Producto, Long> {
    List<Producto> findByEstadoTrue();

    @Query("SELECT p FROM Producto p WHERE p.estado = true AND p.stockActual <= p.stockMinimo")
    List<Producto> findProductosBajoStock();
}
