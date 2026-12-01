package com.api.mgi_b.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "alquiler")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Alquiler {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_alquiler")
    private Long idAlquiler;

    @Column(name = "numero_contrato", nullable = false, unique = true, length = 20)
    private String numeroContrato;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cotizacion")
    private Cotizacion cotizacion;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_equipo")
    private Equipo equipo;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_servicio")
    private Servicio servicio;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_tecnico_entrega", nullable = false)
    private Empleado tecnicoEntrega;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_registro", nullable = false)
    private Usuario usuarioRegistro;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDate fechaInicio;

    @Column(name = "fecha_fin_programada", nullable = false)
    private LocalDate fechaFinProgramada;

    @Column(name = "fecha_devolucion_real")
    private LocalDateTime fechaDevolucionReal;

    @Builder.Default
    @Column(name = "costo_operativo", nullable = false, precision = 10, scale = 2)
    private BigDecimal costoOperativo = BigDecimal.ZERO;

    @Column(name = "monto_alquiler", nullable = false, precision = 10, scale = 2)
    private BigDecimal montoAlquiler;

    @Builder.Default
    @Column(name = "penalidad_danos", nullable = false, precision = 10, scale = 2)
    private BigDecimal penalidadDanos = BigDecimal.ZERO;

    @Column(name = "monto_total_alquiler", nullable = false, precision = 10, scale = 2)
    private BigDecimal montoTotalAlquiler;

    @Column(name = "saldo_pendiente", nullable = false, precision = 10, scale = 2)
    private BigDecimal saldoPendiente;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_pago", nullable = false)
    private EstadoPago estadoPago = EstadoPago.PENDIENTE;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_alquiler", nullable = false)
    private EstadoAlquiler estadoAlquiler = EstadoAlquiler.ACTIVO;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_devolucion", nullable = false)
    private EstadoDevolucion estadoDevolucion = EstadoDevolucion.PENDIENTE;

    @Column(name = "observaciones_inspeccion", columnDefinition = "TEXT")
    private String observacionesInspeccion;

    public enum EstadoPago {
        PENDIENTE, PAGO_PARCIAL, PAGADO
    }

    public enum EstadoAlquiler {
        ACTIVO, FINALIZADO, LIQUIDADO, ANULADO
    }

    public enum EstadoDevolucion {
        PENDIENTE, SIN_DANOS, CON_DANOS
    }
}
