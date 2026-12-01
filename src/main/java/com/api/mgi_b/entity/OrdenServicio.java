package com.api.mgi_b.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "orden_servicio")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrdenServicio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orden_servicio")
    private Long idOrdenServicio;

    @Column(name = "numero_orden", nullable = false, unique = true, length = 20)
    private String numeroOrden;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cotizacion")
    private Cotizacion cotizacion;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_servicio", nullable = false)
    private Servicio servicio;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_tecnico_asignado", nullable = false)
    private Empleado tecnicoAsignado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_creador", nullable = false)
    private Usuario usuarioCreador;

    @Column(name = "alcance_tecnico", nullable = false, columnDefinition = "TEXT")
    private String alcanceTecnico;

    @Column(name = "fecha_programada_inicio", nullable = false)
    private LocalDate fechaProgramadaInicio;

    @Column(name = "fecha_programada_fin", nullable = false)
    private LocalDate fechaProgramadaFin;

    @Column(name = "fecha_real_inicio")
    private LocalDateTime fechaRealInicio;

    @Column(name = "fecha_real_fin")
    private LocalDateTime fechaRealFin;

    @Builder.Default
    @Column(name = "costo_operativo_estimado", nullable = false, precision = 10, scale = 2)
    private BigDecimal costoOperativoEstimado = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "costo_operativo_real", nullable = false, precision = 10, scale = 2)
    private BigDecimal costoOperativoReal = BigDecimal.ZERO;

    @Column(name = "monto_acordado", nullable = false, precision = 10, scale = 2)
    private BigDecimal montoAcordado;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_ejecucion", nullable = false)
    private EstadoEjecucion estadoEjecucion = EstadoEjecucion.PROGRAMADA;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_conformidad", nullable = false)
    private EstadoConformidad estadoConformidad = EstadoConformidad.PENDIENTE;

    @Column(name = "observaciones_conformidad", columnDefinition = "TEXT")
    private String observacionesConformidad;

    @Column(name = "fecha_conformidad")
    private LocalDateTime fechaConformidad;

    public enum EstadoEjecucion {
        PROGRAMADA, EN_PROCESO, TERMINADA, OBSERVADA, CANCELADA
    }

    public enum EstadoConformidad {
        PENDIENTE, CONFORME, CON_RECLAMO
    }
}
