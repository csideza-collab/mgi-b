package com.api.mgi_b.controller;

import com.api.mgi_b.entity.*;
import com.api.mgi_b.repository.*;
import com.api.mgi_b.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/cotizaciones")
@RequiredArgsConstructor
public class CotizacionController {

    private final CotizacionRepository cotizacionRepository;
    private final SolicitudRepository solicitudRepository;
    private final ClienteRepository clienteRepository;
    private final ServicioRepository servicioRepository;
    private final ProductoRepository productoRepository;
    private final EquipoRepository equipoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public List<CotizacionResponse> listar() {
        return cotizacionRepository.findAllByOrderByFechaEmisionDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<CotizacionResponse> obtenerPorId(@PathVariable Long id) {
        Cotizacion cot = cotizacionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Cotización no encontrada"));
        return ResponseEntity.ok(toResponse(cot));
    }

    @GetMapping("/por-vencer")
    public List<CotizacionResponse> listarPorVencer() {
        LocalDate hoy = LocalDate.now();
        return cotizacionRepository
                .findByEstadoAndFechaVencimientoBetween(Cotizacion.EstadoCotizacion.ENVIADA, hoy, hoy.plusDays(3))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<CotizacionResponse> crear(
            @RequestBody CotizacionRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        if (req.getItems() == null || req.getItems().isEmpty()) {
            throw new RuntimeException("La cotización debe incluir al menos un ítem");
        }

        Cliente cliente = clienteRepository.findById(req.getIdCliente())
                .orElseThrow(() -> new RuntimeException("Cliente no encontrado"));

        Solicitud solicitud = null;
        if (req.getIdSolicitud() != null) {
            solicitud = solicitudRepository.findById(req.getIdSolicitud())
                    .orElseThrow(() -> new RuntimeException("Solicitud no encontrada"));
            solicitud.setEstado(Solicitud.EstadoSolicitud.COTIZADA);
            solicitudRepository.save(solicitud);
        }

        Usuario comercial = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        long correlativo = cotizacionRepository.count() + 1;
        String numeroCot = String.format("COT-%04d", correlativo);

        LocalDate emision = LocalDate.now();
        LocalDate vencimiento = req.getFechaVencimiento() != null ? req.getFechaVencimiento() : emision.plusDays(15);

        Cotizacion cotizacion = Cotizacion.builder()
                .numeroCotizacion(numeroCot)
                .solicitud(solicitud)
                .cliente(cliente)
                .usuarioComercial(comercial)
                .fechaEmision(emision)
                .fechaVencimiento(vencimiento)
                .condicionesComerciales(req.getCondicionesComerciales())
                .enviadaCorreo(false)
                .estado(Cotizacion.EstadoCotizacion.BORRADOR)
                .build();

        List<DetalleCotizacion> detalles = new ArrayList<>();
        BigDecimal subtotalAcumulado = BigDecimal.ZERO;

        for (ItemCotizacionRequest itemReq : req.getItems()) {
            int cantidad = itemReq.getCantidad() != null && itemReq.getCantidad() > 0 ? itemReq.getCantidad() : 1;
            int dias = itemReq.getDiasAlquiler() != null && itemReq.getDiasAlquiler() > 0 ? itemReq.getDiasAlquiler() : 1;

            Servicio servicio = null;
            Producto producto = null;
            Equipo equipo = null;
            BigDecimal precioUnitario = itemReq.getPrecioUnitario();
            String descripcion = itemReq.getDescripcionItem();

            if (itemReq.getTipoItem() == DetalleCotizacion.TipoItemCotizacion.SERVICIO) {
                servicio = servicioRepository.findById(itemReq.getIdReferencia())
                        .orElseThrow(() -> new RuntimeException("Servicio no encontrado: ID " + itemReq.getIdReferencia()));
                if (precioUnitario == null) {
                    precioUnitario = servicio.getTarifaComercial();
                }
                if (descripcion == null || descripcion.isBlank()) {
                    descripcion = servicio.getNombre();
                }
            } else if (itemReq.getTipoItem() == DetalleCotizacion.TipoItemCotizacion.PRODUCTO) {
                producto = productoRepository.findById(itemReq.getIdReferencia())
                        .orElseThrow(() -> new RuntimeException("Producto no encontrado: ID " + itemReq.getIdReferencia()));
                if (precioUnitario == null) {
                    precioUnitario = producto.getPrecioVenta();
                }
                if (descripcion == null || descripcion.isBlank()) {
                    descripcion = producto.getNombre();
                }
            } else if (itemReq.getTipoItem() == DetalleCotizacion.TipoItemCotizacion.ALQUILER) {
                equipo = equipoRepository.findById(itemReq.getIdReferencia())
                        .orElseThrow(() -> new RuntimeException("Equipo no encontrado: ID " + itemReq.getIdReferencia()));
                if (precioUnitario == null) {
                    precioUnitario = equipo.getTarifaAlquilerDia();
                }
                if (descripcion == null || descripcion.isBlank()) {
                    descripcion = "Alquiler de " + equipo.getNombre();
                }
            } else {
                throw new RuntimeException("Tipo de ítem inválido");
            }

            BigDecimal subtotalLinea = precioUnitario.multiply(BigDecimal.valueOf(cantidad));
            if (itemReq.getTipoItem() == DetalleCotizacion.TipoItemCotizacion.ALQUILER) {
                subtotalLinea = subtotalLinea.multiply(BigDecimal.valueOf(dias));
            }
            subtotalLinea = subtotalLinea.setScale(2, RoundingMode.HALF_UP);
            subtotalAcumulado = subtotalAcumulado.add(subtotalLinea);

            detalles.add(DetalleCotizacion.builder()
                    .cotizacion(cotizacion)
                    .tipoItem(itemReq.getTipoItem())
                    .servicio(servicio)
                    .producto(producto)
                    .equipo(equipo)
                    .descripcionItem(descripcion)
                    .cantidad(cantidad)
                    .diasAlquiler(dias)
                    .precioUnitario(precioUnitario)
                    .subtotalLinea(subtotalLinea)
                    .build());
        }

        BigDecimal igv = subtotalAcumulado.multiply(new BigDecimal("0.18")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotalAcumulado.add(igv).setScale(2, RoundingMode.HALF_UP);

        cotizacion.setSubtotal(subtotalAcumulado);
        cotizacion.setIgv(igv);
        cotizacion.setTotal(total);
        cotizacion.setDetalles(detalles);

        Cotizacion guardada = cotizacionRepository.save(cotizacion);

        auditoriaService.registrar(
                comercial,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "cotizacion",
                guardada.getIdCotizacion().toString(),
                "Emisión de cotización " + numeroCot + " por S/ " + total,
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(guardada));
    }

    @PutMapping("/{id}/enviar")
    @Transactional
    public ResponseEntity<CotizacionResponse> marcarEnviada(
            @PathVariable Long id,
            Authentication auth,
            HttpServletRequest httpReq) {

        Cotizacion cot = cotizacionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Cotización no encontrada"));

        cot.setEnviadaCorreo(true);
        cot.setFechaEnvioCorreo(LocalDateTime.now());
        if (cot.getEstado() == Cotizacion.EstadoCotizacion.BORRADOR) {
            cot.setEstado(Cotizacion.EstadoCotizacion.ENVIADA);
        }
        cotizacionRepository.save(cot);

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.UPDATE,
                "cotizacion",
                cot.getIdCotizacion().toString(),
                "Cotización " + cot.getNumeroCotizacion() + " enviada al correo " + cot.getCliente().getCorreo(),
                httpReq);

        return ResponseEntity.ok(toResponse(cot));
    }

    @PutMapping("/{id}/estado")
    @Transactional
    public ResponseEntity<CotizacionResponse> cambiarEstado(
            @PathVariable Long id,
            @RequestBody EstadoCotizacionRequest body,
            Authentication auth,
            HttpServletRequest httpReq) {

        Cotizacion cot = cotizacionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Cotización no encontrada"));

        cot.setEstado(body.getEstado());
        cotizacionRepository.save(cot);

        if (body.getEstado() == Cotizacion.EstadoCotizacion.ACEPTADA && cot.getSolicitud() != null) {
            Solicitud sol = cot.getSolicitud();
            sol.setEstado(Solicitud.EstadoSolicitud.ATENDIDA);
            solicitudRepository.save(sol);
        }

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.UPDATE,
                "cotizacion",
                cot.getIdCotizacion().toString(),
                "Estado de cotización " + cot.getNumeroCotizacion() + " actualizado a " + body.getEstado(),
                httpReq);

        return ResponseEntity.ok(toResponse(cot));
    }

    private CotizacionResponse toResponse(Cotizacion c) {
        String comercialNombre = c.getUsuarioComercial() != null && c.getUsuarioComercial().getEmpleado() != null
                ? c.getUsuarioComercial().getEmpleado().getNombres() + " " + c.getUsuarioComercial().getEmpleado().getApellidos()
                : "";

        List<DetalleItemResponse> itemsResp = c.getDetalles() != null
                ? c.getDetalles().stream().map(d -> DetalleItemResponse.builder()
                                                    .idDetalleCotizacion(d.getIdDetalleCotizacion())
                                                    .tipoItem(d.getTipoItem())
                                                    .idServicio(d.getServicio() != null ? d.getServicio().getIdServicio() : null)
                                                    .idProducto(d.getProducto() != null ? d.getProducto().getIdProducto() : null)
                                                    .idEquipo(d.getEquipo() != null ? d.getEquipo().getIdEquipo() : null)
                                                    .descripcionItem(d.getDescripcionItem())
                                                    .cantidad(d.getCantidad())
                                                    .diasAlquiler(d.getDiasAlquiler())
                                                    .precioUnitario(d.getPrecioUnitario())
                                                    .subtotalLinea(d.getSubtotalLinea())
                                                    .build()).toList()
                : List.of();

        return CotizacionResponse.builder()
                .idCotizacion(c.getIdCotizacion())
                .numeroCotizacion(c.getNumeroCotizacion())
                .idSolicitud(c.getSolicitud() != null ? c.getSolicitud().getIdSolicitud() : null)
                .codigoSolicitud(c.getSolicitud() != null ? c.getSolicitud().getCodigoSolicitud() : null)
                .idCliente(c.getCliente().getIdCliente())
                .clienteNombre(c.getCliente().getRazonSocialNombre())
                .clienteDocumento(c.getCliente().getNumeroDocumento())
                .clienteCorreo(c.getCliente().getCorreo())
                .comercialNombre(comercialNombre)
                .fechaEmision(c.getFechaEmision())
                .fechaVencimiento(c.getFechaVencimiento())
                .subtotal(c.getSubtotal())
                .igv(c.getIgv())
                .total(c.getTotal())
                .condicionesComerciales(c.getCondicionesComerciales())
                .enviadaCorreo(c.getEnviadaCorreo())
                .fechaEnvioCorreo(c.getFechaEnvioCorreo())
                .estado(c.getEstado())
                .detalles(itemsResp)
                .build();
    }

    @Data
    public static class CotizacionRequest {
        private Long idCliente;
        private Long idSolicitud;
        private LocalDate fechaVencimiento;
        private String condicionesComerciales;
        private List<ItemCotizacionRequest> items;
    }

    @Data
    public static class ItemCotizacionRequest {
        private DetalleCotizacion.TipoItemCotizacion tipoItem;
        private Long idReferencia;
        private String descripcionItem;
        private Integer cantidad;
        private Integer diasAlquiler;
        private BigDecimal precioUnitario;
    }

    @Data
    public static class EstadoCotizacionRequest {
        private Cotizacion.EstadoCotizacion estado;
    }

    @Data
    @Builder
    public static class CotizacionResponse {
        private Long idCotizacion;
        private String numeroCotizacion;
        private Long idSolicitud;
        private String codigoSolicitud;
        private Long idCliente;
        private String clienteNombre;
        private String clienteDocumento;
        private String clienteCorreo;
        private String comercialNombre;
        private LocalDate fechaEmision;
        private LocalDate fechaVencimiento;
        private BigDecimal subtotal;
        private BigDecimal igv;
        private BigDecimal total;
        private String condicionesComerciales;
        private Boolean enviadaCorreo;
        private LocalDateTime fechaEnvioCorreo;
        private Cotizacion.EstadoCotizacion estado;
        private List<DetalleItemResponse> detalles;
    }

    @Data
    @Builder
    public static class DetalleItemResponse {
        private Long idDetalleCotizacion;
        private DetalleCotizacion.TipoItemCotizacion tipoItem;
        private Long idServicio;
        private Long idProducto;
        private Long idEquipo;
        private String descripcionItem;
        private Integer cantidad;
        private Integer diasAlquiler;
        private BigDecimal precioUnitario;
        private BigDecimal subtotalLinea;
    }
}
