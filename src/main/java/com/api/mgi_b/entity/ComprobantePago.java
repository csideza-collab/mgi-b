package com.api.mgi_b.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "comprobante_pago")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComprobantePago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_comprobante")
    private Long idComprobante;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_venta")
    private Venta venta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_alquiler")
    private Alquiler alquiler;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_comprobante", nullable = false)
    private TipoComprobante tipoComprobante;

    @Column(nullable = false, length = 10)
    private String serie;

    @Column(name = "numero_correlativo", nullable = false)
    private Integer numeroCorrelativo;

    @Column(name = "ruc_dni_receptor", nullable = false, length = 11)
    private String rucDniReceptor;

    @Column(name = "razon_social_receptor", nullable = false, length = 180)
    private String razonSocialReceptor;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal igv;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Column(name = "fecha_emision", insertable = false, updatable = false)
    private LocalDateTime fechaEmision;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoComprobante estado = EstadoComprobante.EMITIDO;

    @Column(name = "motivo_anulacion", length = 250)
    private String motivoAnulacion;

    public enum TipoComprobante {
        BOLETA, FACTURA, COMPROBANTE_INTERNO
    }

    public enum EstadoComprobante {
        EMITIDO, ANULADO
    }
}
