package com.api.mgi_b.repository;

import com.api.mgi_b.entity.ComprobantePago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComprobantePagoRepository extends JpaRepository<ComprobantePago, Long> {
    @Query("SELECT COALESCE(MAX(c.numeroCorrelativo), 0) FROM ComprobantePago c WHERE c.tipoComprobante = :tipo AND c.serie = :serie")
    Integer obtenerUltimoCorrelativo(@Param("tipo") ComprobantePago.TipoComprobante tipo, @Param("serie") String serie);
}
