package com.api.mgi_b.repository;

import com.api.mgi_b.entity.Empleado;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EmpleadoRepository extends JpaRepository<Empleado, Long> {
    boolean existsByDni(String dni);
    List<Empleado> findByEstadoTrue();
}
