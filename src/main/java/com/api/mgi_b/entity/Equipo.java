package com.api.mgi_b.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "equipo")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Equipo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_equipo")
    private Long idEquipo;

    @Column(name = "codigo_inventario", nullable = false, unique = true, length = 30)
    private String codigoInventario;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(name = "marca_modelo", length = 120)
    private String marcaModelo;

    @Column(name = "numero_serie", unique = true, length = 80)
    private String numeroSerie;

    @Builder.Default
    @Column(name = "costo_operativo_base", nullable = false, precision = 10, scale = 2)
    private BigDecimal costoOperativoBase = BigDecimal.ZERO;

    @Column(name = "tarifa_alquiler_dia", nullable = false, precision = 10, scale = 2)
    private BigDecimal tarifaAlquilerDia;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_operativo", nullable = false)
    private EstadoOperativo estadoOperativo = EstadoOperativo.DISPONIBLE;

    @Builder.Default
    @Column(nullable = false)
    private Boolean estado = true;

    @Column(name = "fecha_creacion", insertable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    public enum EstadoOperativo {
        DISPONIBLE, ALQUILADO, MANTENIMIENTO, DANADO
    }
}
