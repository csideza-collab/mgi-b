package com.api.mgi_b.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "seguimiento_orden_servicio")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SeguimientoOrdenServicio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_seguimiento")
    private Long idSeguimiento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_orden_servicio", nullable = false)
    private OrdenServicio ordenServicio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_registrado", nullable = false)
    private EstadoSeguimiento estadoRegistrado;

    @Builder.Default
    @Column(name = "porcentaje_avance", nullable = false, columnDefinition = "TINYINT UNSIGNED")
    private Integer porcentajeAvance = 0;

    @Column(name = "informe_tecnico", nullable = false, columnDefinition = "TEXT")
    private String informeTecnico;

    @Column(name = "observacion_cliente", columnDefinition = "TEXT")
    private String observacionCliente;

    @Builder.Default
    @Column(name = "es_subsanacion", nullable = false)
    private Boolean esSubsanacion = false;

    @Column(name = "fecha_registro", insertable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    public enum EstadoSeguimiento {
        PROGRAMADA, EN_PROCESO, TERMINADA, OBSERVADA, SUBSANACION
    }
}
