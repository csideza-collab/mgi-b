package com.api.mgi_b.repository;

import com.api.mgi_b.entity.GastoOperativo;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface GastoOperativoRepository extends JpaRepository<GastoOperativo, Long> {
    List<GastoOperativo> findByFechaGastoBetweenOrderByFechaGastoDesc(LocalDate inicio, LocalDate fin);
}
