package com.api.mgi_b.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "pago")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pago")
    private Long idPago;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_venta")
    private Venta venta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_alquiler")
    private Alquiler alquiler;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario_registro", nullable = false)
    private Usuario usuarioRegistro;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_pago", nullable = false)
    private TipoPago tipoPago;

    @Enumerated(EnumType.STRING)
    @Column(name = "medio_pago", nullable = false)
    private MedioPago medioPago;

    @Column(name = "numero_operacion", length = 60)
    private String numeroOperacion;

    @Column(name = "monto_pagado", nullable = false, precision = 10, scale = 2)
    private BigDecimal montoPagado;

    @Column(name = "fecha_abono", insertable = false, updatable = false)
    private LocalDateTime fechaAbono;

    @Column(length = 250)
    private String observacion;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoRegistroPago estado = EstadoRegistroPago.REGISTRADO;

    public enum TipoPago {
        ADELANTO, ABONO_PARCIAL, CANCELACION_TOTAL
    }

    public enum MedioPago {
        EFECTIVO, TRANSFERENCIA, DEPOSITO_BANCARIO, TARJETA, BILLETERA_DIGITAL
    }

    public enum EstadoRegistroPago {
        REGISTRADO, ANULADO
    }
}
