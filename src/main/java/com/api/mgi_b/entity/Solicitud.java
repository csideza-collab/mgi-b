package com.api.mgi_b.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "solicitud")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Solicitud {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_solicitud")
    private Long idSolicitud;

    @Column(name = "codigo_solicitud", nullable = false, unique = true, length = 20)
    private String codigoSolicitud;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_registro", nullable = false)
    private Usuario usuarioRegistro;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_servicio_principal")
    private Servicio servicioPrincipal;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_solicitud", nullable = false)
    private TipoSolicitud tipoSolicitud = TipoSolicitud.SERVICIO_TECNICO;

    @Column(name = "descripcion_requerimiento", nullable = false, columnDefinition = "TEXT")
    private String descripcionRequerimiento;

    @Column(name = "fecha_solicitud", insertable = false, updatable = false)
    private LocalDateTime fechaSolicitud;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoSolicitud estado = EstadoSolicitud.PENDIENTE;

    public enum TipoSolicitud {
        SERVICIO_TECNICO, ALQUILER, PRODUCTO, MIXTO
    }

    public enum EstadoSolicitud {
        PENDIENTE, EN_EVALUACION, COTIZADA, ATENDIDA, CANCELADA
    }
}
