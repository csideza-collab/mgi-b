package com.api.mgi_b.repository;

import com.api.mgi_b.entity.BitacoraAuditoria;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BitacoraAuditoriaRepository extends JpaRepository<BitacoraAuditoria, Long> {
    List<BitacoraAuditoria> findTop100ByOrderByFechaHoraDesc();
}
