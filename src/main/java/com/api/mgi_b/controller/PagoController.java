package com.api.mgi_b.controller;

import com.api.mgi_b.entity.Alquiler;
import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Cliente;
import com.api.mgi_b.entity.ComprobantePago;
import com.api.mgi_b.entity.Pago;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.entity.Venta;
import com.api.mgi_b.repository.AlquilerRepository;
import com.api.mgi_b.repository.ComprobantePagoRepository;
import com.api.mgi_b.repository.PagoRepository;
import com.api.mgi_b.repository.UsuarioRepository;
import com.api.mgi_b.repository.VentaRepository;
import com.api.mgi_b.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PagoController {

    private final PagoRepository pagoRepository;
    private final VentaRepository ventaRepository;
    private final AlquilerRepository alquilerRepository;
    private final ComprobantePagoRepository comprobanteRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping("/pagos/venta/{idVenta}")
    public List<PagoResponse> listarPorVenta(@PathVariable Long idVenta) {
        return pagoRepository.findByVentaIdVentaOrderByFechaAbonoDesc(idVenta)
                .stream()
                .map(this::toPagoResponse)
                .toList();
    }

    @GetMapping("/pagos/alquiler/{idAlquiler}")
    public List<PagoResponse> listarPorAlquiler(@PathVariable Long idAlquiler) {
        return pagoRepository.findByAlquilerIdAlquilerOrderByFechaAbonoDesc(idAlquiler)
                .stream()
                .map(this::toPagoResponse)
                .toList();
    }

    @PostMapping("/pagos")
    @Transactional
    public ResponseEntity<PagoResponse> registrarPago(
            @RequestBody PagoRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        if (req.getIdVenta() == null && req.getIdAlquiler() == null) {
            throw new RuntimeException("Debe especificar una venta o un alquiler para registrar el pago");
        }
        if (req.getMontoPagado() == null || req.getMontoPagado().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("El monto pagado debe ser mayor a 0");
        }

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        BigDecimal monto = req.getMontoPagado().setScale(2, RoundingMode.HALF_UP);
        Venta venta = null;
        Alquiler alquiler = null;
        String docRef;

        if (req.getIdVenta() != null) {
            venta = ventaRepository.findById(req.getIdVenta())
                    .orElseThrow(() -> new RuntimeException("Venta no encontrada"));

            if (venta.getEstadoVenta() == Venta.EstadoVenta.ANULADA) {
                throw new RuntimeException("No se puede registrar pagos en una venta anulada");
            }
            if (monto.compareTo(venta.getSaldoPendiente()) > 0) {
                throw new RuntimeException("El monto excede el saldo pendiente de la venta (S/ " + venta.getSaldoPendiente() + ")");
            }

            BigDecimal nuevoSaldo = venta.getSaldoPendiente().subtract(monto).setScale(2, RoundingMode.HALF_UP);
            venta.setSaldoPendiente(nuevoSaldo);
            venta.setEstadoPago(nuevoSaldo.compareTo(BigDecimal.ZERO) == 0
                    ? Alquiler.EstadoPago.PAGADO
                    : Alquiler.EstadoPago.PAGO_PARCIAL);
            ventaRepository.save(venta);
            docRef = venta.getNumeroVenta();
        } else {
            alquiler = alquilerRepository.findById(req.getIdAlquiler())
                    .orElseThrow(() -> new RuntimeException("Contrato de alquiler no encontrado"));

            if (alquiler.getEstadoAlquiler() == Alquiler.EstadoAlquiler.ANULADO) {
                throw new RuntimeException("No se puede registrar pagos en un alquiler anulado");
            }
            if (monto.compareTo(alquiler.getSaldoPendiente()) > 0) {
                throw new RuntimeException("El monto excede el saldo pendiente del alquiler (S/ " + alquiler.getSaldoPendiente() + ")");
            }

            BigDecimal nuevoSaldo = alquiler.getSaldoPendiente().subtract(monto).setScale(2, RoundingMode.HALF_UP);
            alquiler.setSaldoPendiente(nuevoSaldo);
            if (nuevoSaldo.compareTo(BigDecimal.ZERO) == 0) {
                alquiler.setEstadoPago(Alquiler.EstadoPago.PAGADO);
                if (alquiler.getEstadoAlquiler() == Alquiler.EstadoAlquiler.FINALIZADO) {
                    alquiler.setEstadoAlquiler(Alquiler.EstadoAlquiler.LIQUIDADO);
                }
            } else {
                alquiler.setEstadoPago(Alquiler.EstadoPago.PAGO_PARCIAL);
            }
            alquilerRepository.save(alquiler);
            docRef = alquiler.getNumeroContrato();
        }

        Pago pago = pagoRepository.save(Pago.builder()
                .venta(venta)
                .alquiler(alquiler)
                .usuarioRegistro(usuario)
                .tipoPago(req.getTipoPago())
                .medioPago(req.getMedioPago())
                .numeroOperacion(req.getNumeroOperacion())
                .montoPagado(monto)
                .observacion(req.getObservacion())
                .estado(Pago.EstadoRegistroPago.REGISTRADO)
                .build());

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "pago",
                pago.getIdPago().toString(),
                "Abono de S/ " + monto + " registrado para " + docRef,
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toPagoResponse(pago));
    }

    @GetMapping("/comprobantes")
    public List<ComprobanteResponse> listarComprobantes() {
        return comprobanteRepository.findAll()
                .stream()
                .map(this::toComprobanteResponse)
                .toList();
    }

    @PostMapping("/comprobantes")
    @Transactional
    public ResponseEntity<ComprobanteResponse> emitirComprobante(
            @RequestBody ComprobanteRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        if (req.getIdVenta() == null && req.getIdAlquiler() == null) {
            throw new RuntimeException("Debe asociar el comprobante a una venta o a un alquiler");
        }

        Venta venta = null;
        Alquiler alquiler = null;
        Cliente cliente;
        BigDecimal total;

        if (req.getIdVenta() != null) {
            venta = ventaRepository.findById(req.getIdVenta())
                    .orElseThrow(() -> new RuntimeException("Venta no encontrada"));
            if (venta.getEstadoVenta() == Venta.EstadoVenta.ANULADA) {
                throw new RuntimeException("No se puede emitir comprobante de una venta anulada");
            }
            cliente = venta.getCliente();
            total = venta.getTotal();
        } else {
            alquiler = alquilerRepository.findById(req.getIdAlquiler())
                    .orElseThrow(() -> new RuntimeException("Alquiler no encontrado"));
            cliente = alquiler.getCliente();
            total = alquiler.getMontoTotalAlquiler();
        }

        ComprobantePago.TipoComprobante tipo = req.getTipoComprobante();
        if (tipo == ComprobantePago.TipoComprobante.FACTURA && cliente.getNumeroDocumento().length() != 11) {
            throw new RuntimeException("Para emitir FACTURA el cliente debe contar con RUC de 11 dígitos");
        }

        String serie = switch (tipo) {
            case FACTURA -> "F001";
            case BOLETA -> "B001";
            case COMPROBANTE_INTERNO -> "CI01";
        };

        int siguienteCorrelativo = comprobanteRepository.obtenerUltimoCorrelativo(tipo, serie) + 1;
        BigDecimal subtotal = total.divide(new BigDecimal("1.18"), 2, RoundingMode.HALF_UP);
        BigDecimal igv = total.subtract(subtotal).setScale(2, RoundingMode.HALF_UP);

        ComprobantePago comprobante = comprobanteRepository.save(ComprobantePago.builder()
                .venta(venta)
                .alquiler(alquiler)
                .tipoComprobante(tipo)
                .serie(serie)
                .numeroCorrelativo(siguienteCorrelativo)
                .rucDniReceptor(cliente.getNumeroDocumento())
                .razonSocialReceptor(cliente.getRazonSocialNombre())
                .subtotal(subtotal)
                .igv(igv)
                .total(total)
                .estado(ComprobantePago.EstadoComprobante.EMITIDO)
                .build());

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "comprobante_pago",
                comprobante.getIdComprobante().toString(),
                "Emisión de " + tipo + " " + serie + "-" + String.format("%06d", siguienteCorrelativo),
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toComprobanteResponse(comprobante));
    }

    private PagoResponse toPagoResponse(Pago p) {
        return PagoResponse.builder()
                .idPago(p.getIdPago())
                .idVenta(p.getVenta() != null ? p.getVenta().getIdVenta() : null)
                .numeroVenta(p.getVenta() != null ? p.getVenta().getNumeroVenta() : null)
                .idAlquiler(p.getAlquiler() != null ? p.getAlquiler().getIdAlquiler() : null)
                .numeroContrato(p.getAlquiler() != null ? p.getAlquiler().getNumeroContrato() : null)
                .tipoPago(p.getTipoPago())
                .medioPago(p.getMedioPago())
                .numeroOperacion(p.getNumeroOperacion())
                .montoPagado(p.getMontoPagado())
                .fechaAbono(p.getFechaAbono())
                .observacion(p.getObservacion())
                .estado(p.getEstado())
                .build();
    }

    private ComprobanteResponse toComprobanteResponse(ComprobantePago c) {
        return ComprobanteResponse.builder()
                .idComprobante(c.getIdComprobante())
                .idVenta(c.getVenta() != null ? c.getVenta().getIdVenta() : null)
                .idAlquiler(c.getAlquiler() != null ? c.getAlquiler().getIdAlquiler() : null)
                .tipoComprobante(c.getTipoComprobante())
                .serie(c.getSerie())
                .numeroCorrelativo(c.getNumeroCorrelativo())
                .numeroCompleto(c.getSerie() + "-" + String.format("%06d", c.getNumeroCorrelativo()))
                .rucDniReceptor(c.getRucDniReceptor())
                .razonSocialReceptor(c.getRazonSocialReceptor())
                .subtotal(c.getSubtotal())
                .igv(c.getIgv())
                .total(c.getTotal())
                .fechaEmision(c.getFechaEmision())
                .estado(c.getEstado())
                .build();
    }

    @Data
    public static class PagoRequest {
        private Long idVenta;
        private Long idAlquiler;
        private Pago.TipoPago tipoPago;
        private Pago.MedioPago medioPago;
        private String numeroOperacion;
        private BigDecimal montoPagado;
        private String observacion;
    }

    @Data
    public static class ComprobanteRequest {
        private Long idVenta;
        private Long idAlquiler;
        private ComprobantePago.TipoComprobante tipoComprobante;
    }

    @Data
    @Builder
    public static class PagoResponse {
        private Long idPago;
        private Long idVenta;
        private String numeroVenta;
        private Long idAlquiler;
        private String numeroContrato;
        private Pago.TipoPago tipoPago;
        private Pago.MedioPago medioPago;
        private String numeroOperacion;
        private BigDecimal montoPagado;
        private LocalDateTime fechaAbono;
        private String observacion;
        private Pago.EstadoRegistroPago estado;
    }

    @Data
    @Builder
    public static class ComprobanteResponse {
        private Long idComprobante;
        private Long idVenta;
        private Long idAlquiler;
        private ComprobantePago.TipoComprobante tipoComprobante;
        private String serie;
        private Integer numeroCorrelativo;
        private String numeroCompleto;
        private String rucDniReceptor;
        private String razonSocialReceptor;
        private BigDecimal subtotal;
        private BigDecimal igv;
        private BigDecimal total;
        private LocalDateTime fechaEmision;
        private ComprobantePago.EstadoComprobante estado;
    }
}
