package com.api.mgi_b.controller;

import com.api.mgi_b.entity.Alquiler;
import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Cliente;
import com.api.mgi_b.entity.Cotizacion;
import com.api.mgi_b.entity.DetalleVenta;
import com.api.mgi_b.entity.MovimientoInventario;
import com.api.mgi_b.entity.OrdenServicio;
import com.api.mgi_b.entity.Producto;
import com.api.mgi_b.entity.Servicio;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.entity.Venta;
import com.api.mgi_b.repository.ClienteRepository;
import com.api.mgi_b.repository.CotizacionRepository;
import com.api.mgi_b.repository.MovimientoInventarioRepository;
import com.api.mgi_b.repository.OrdenServicioRepository;
import com.api.mgi_b.repository.ProductoRepository;
import com.api.mgi_b.repository.ServicioRepository;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/ventas")
@RequiredArgsConstructor
public class VentaController {

    private final VentaRepository ventaRepository;
    private final ClienteRepository clienteRepository;
    private final OrdenServicioRepository ordenServicioRepository;
    private final CotizacionRepository cotizacionRepository;
    private final ServicioRepository servicioRepository;
    private final ProductoRepository productoRepository;
    private final MovimientoInventarioRepository movimientoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public List<VentaResponse> listar(@RequestParam(required = false) Long idCliente) {
        List<Venta> lista = idCliente != null
                ? ventaRepository.findByClienteIdClienteOrderByFechaVentaDesc(idCliente)
                : ventaRepository.findAllByOrderByFechaVentaDesc();
        return lista.stream().map(this::toResponse).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<VentaResponse> obtenerPorId(@PathVariable Long id) {
        Venta venta = ventaRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Venta no encontrada"));
        return ResponseEntity.ok(toResponse(venta));
    }

    @PostMapping
    @Transactional
    public ResponseEntity<VentaResponse> registrar(
            @RequestBody VentaRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        if (req.getItems() == null || req.getItems().isEmpty()) {
            throw new RuntimeException("La venta debe contener al menos un ítem");
        }

        Cliente cliente = clienteRepository.findById(req.getIdCliente())
                .orElseThrow(() -> new RuntimeException("Cliente no encontrado"));

        OrdenServicio ordenServicio = null;
        if (req.getIdOrdenServicio() != null) {
            ordenServicio = ordenServicioRepository.findById(req.getIdOrdenServicio())
                    .orElseThrow(() -> new RuntimeException("Orden de servicio no encontrada"));
        }

        Cotizacion cotizacion = null;
        if (req.getIdCotizacion() != null) {
            cotizacion = cotizacionRepository.findById(req.getIdCotizacion())
                    .orElseThrow(() -> new RuntimeException("Cotización no encontrada"));
        }

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        long correlativo = ventaRepository.count() + 1;
        String numeroVenta = String.format("VTA-%04d", correlativo);

        Venta venta = Venta.builder()
                .numeroVenta(numeroVenta)
                .cliente(cliente)
                .ordenServicio(ordenServicio)
                .cotizacion(cotizacion)
                .usuarioRegistro(usuario)
                .porcentajeIgv(new BigDecimal("18.00"))
                .estadoPago(Alquiler.EstadoPago.PENDIENTE)
                .estadoVenta(Venta.EstadoVenta.EMITIDA)
                .build();

        List<DetalleVenta> detalles = new ArrayList<>();
        List<MovimientoInventario> movimientosPendientes = new ArrayList<>();
        BigDecimal subtotalAcumulado = BigDecimal.ZERO;
        boolean tieneServicio = false;
        boolean tieneProducto = false;

        for (ItemVentaRequest itemReq : req.getItems()) {
            int cantidad = itemReq.getCantidad() != null && itemReq.getCantidad() > 0 ? itemReq.getCantidad() : 1;
            Servicio servicio = null;
            Producto producto = null;
            BigDecimal precioUnitario = itemReq.getPrecioUnitario();
            BigDecimal costoUnitario = BigDecimal.ZERO;

            if (itemReq.getTipoItem() == DetalleVenta.TipoItemVenta.SERVICIO) {
                tieneServicio = true;
                servicio = servicioRepository.findById(itemReq.getIdReferencia())
                        .orElseThrow(() -> new RuntimeException("Servicio no encontrado: ID " + itemReq.getIdReferencia()));
                if (precioUnitario == null) {
                    precioUnitario = servicio.getTarifaComercial();
                }
                costoUnitario = servicio.getCostoBase();
            } else if (itemReq.getTipoItem() == DetalleVenta.TipoItemVenta.PRODUCTO) {
                tieneProducto = true;
                producto = productoRepository.findById(itemReq.getIdReferencia())
                        .orElseThrow(() -> new RuntimeException("Producto no encontrado: ID " + itemReq.getIdReferencia()));

                if (producto.getStockActual() < cantidad) {
                    throw new RuntimeException("Stock insuficiente para " + producto.getNombre()
                            + " (Disponible: " + producto.getStockActual() + ")");
                }

                if (precioUnitario == null) {
                    precioUnitario = producto.getPrecioVenta();
                }
                costoUnitario = producto.getCostoCompra();

                int stockAnterior = producto.getStockActual();
                int stockNuevo = stockAnterior - cantidad;
                producto.setStockActual(stockNuevo);
                productoRepository.save(producto);

                movimientosPendientes.add(MovimientoInventario.builder()
                        .producto(producto)
                        .usuario(usuario)
                        .tipoMovimiento(MovimientoInventario.TipoMovimiento.SALIDA_VENTA)
                        .cantidad(cantidad)
                        .stockAnterior(stockAnterior)
                        .stockNuevo(stockNuevo)
                        .referenciaDocumento(numeroVenta)
                        .observacion("Salida automática por venta " + numeroVenta)
                        .build());
            } else {
                throw new RuntimeException("Tipo de ítem de venta inválido");
            }

            BigDecimal subtotalLinea = precioUnitario.multiply(BigDecimal.valueOf(cantidad))
                    .setScale(2, RoundingMode.HALF_UP);
            subtotalAcumulado = subtotalAcumulado.add(subtotalLinea);

            detalles.add(DetalleVenta.builder()
                    .venta(venta)
                    .tipoItem(itemReq.getTipoItem())
                    .servicio(servicio)
                    .producto(producto)
                    .cantidad(cantidad)
                    .precioUnitario(precioUnitario)
                    .costoUnitario(costoUnitario)
                    .subtotalLinea(subtotalLinea)
                    .build());
        }

        Venta.TipoVenta tipoVenta;
        if (tieneServicio && tieneProducto) {
            tipoVenta = Venta.TipoVenta.MIXTA;
        } else if (tieneServicio) {
            tipoVenta = Venta.TipoVenta.SERVICIO;
        } else {
            tipoVenta = Venta.TipoVenta.PRODUCTO;
        }

        BigDecimal igv = subtotalAcumulado.multiply(new BigDecimal("0.18")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotalAcumulado.add(igv).setScale(2, RoundingMode.HALF_UP);

        venta.setTipoVenta(tipoVenta);
        venta.setSubtotal(subtotalAcumulado);
        venta.setIgv(igv);
        venta.setTotal(total);
        venta.setSaldoPendiente(total);
        venta.setDetalles(detalles);

        Venta guardada = ventaRepository.save(venta);
        if (!movimientosPendientes.isEmpty()) {
            movimientoRepository.saveAll(movimientosPendientes);
        }

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "venta",
                guardada.getIdVenta().toString(),
                "Registro de venta " + numeroVenta + " por S/ " + total,
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(guardada));
    }

    @PutMapping("/{id}/anular")
    @Transactional
    public ResponseEntity<VentaResponse> anular(
            @PathVariable Long id,
            @RequestBody AnularVentaRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Venta venta = ventaRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Venta no encontrada"));

        if (venta.getEstadoVenta() == Venta.EstadoVenta.ANULADA) {
            throw new RuntimeException("La venta ya se encuentra anulada");
        }

        if (req.getMotivoAnulacion() == null || req.getMotivoAnulacion().isBlank()) {
            throw new RuntimeException("Debe ingresar el motivo de anulación");
        }

        Usuario admin = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        if (venta.getDetalles() != null) {
            for (DetalleVenta det : venta.getDetalles()) {
                if (det.getTipoItem() == DetalleVenta.TipoItemVenta.PRODUCTO && det.getProducto() != null) {
                    Producto prod = det.getProducto();
                    int stockAnterior = prod.getStockActual();
                    int stockNuevo = stockAnterior + det.getCantidad();
                    prod.setStockActual(stockNuevo);
                    productoRepository.save(prod);

                    movimientoRepository.save(MovimientoInventario.builder()
                            .producto(prod)
                            .usuario(admin)
                            .tipoMovimiento(MovimientoInventario.TipoMovimiento.REVERSION_ANULACION)
                            .cantidad(det.getCantidad())
                            .stockAnterior(stockAnterior)
                            .stockNuevo(stockNuevo)
                            .referenciaDocumento(venta.getNumeroVenta())
                            .observacion("Reversión de stock por anulación: " + req.getMotivoAnulacion())
                            .build());
                }
            }
        }

        venta.setEstadoVenta(Venta.EstadoVenta.ANULADA);
        venta.setMotivoAnulacion(req.getMotivoAnulacion());
        venta.setFechaAnulacion(LocalDateTime.now());
        venta.setUsuarioAnulacion(admin);
        venta.setSaldoPendiente(BigDecimal.ZERO);
        ventaRepository.save(venta);

        auditoriaService.registrar(
                admin,
                BitacoraAuditoria.AccionAuditoria.ANULACION,
                "venta",
                venta.getIdVenta().toString(),
                "Anulación de venta " + venta.getNumeroVenta() + ". Motivo: " + req.getMotivoAnulacion(),
                httpReq);

        return ResponseEntity.ok(toResponse(venta));
    }

    private VentaResponse toResponse(Venta v) {
        List<DetalleVentaResponse> items = v.getDetalles() != null
                ? v.getDetalles().stream().map(d -> DetalleVentaResponse.builder()
                                                    .idDetalleVenta(d.getIdDetalleVenta())
                                                    .tipoItem(d.getTipoItem())
                                                    .idServicio(d.getServicio() != null ? d.getServicio().getIdServicio() : null)
                                                    .idProducto(d.getProducto() != null ? d.getProducto().getIdProducto() : null)
                                                    .descripcion(d.getTipoItem() == DetalleVenta.TipoItemVenta.SERVICIO && d.getServicio() != null
                                                                 ? d.getServicio().getNombre()
                                                                 : (d.getProducto() != null ? d.getProducto().getNombre() : ""))
                                                    .cantidad(d.getCantidad())
                                                    .precioUnitario(d.getPrecioUnitario())
                                                    .costoUnitario(d.getCostoUnitario())
                                                    .subtotalLinea(d.getSubtotalLinea())
                                                    .build()).toList()
                : List.of();

        return VentaResponse.builder()
                .idVenta(v.getIdVenta())
                .numeroVenta(v.getNumeroVenta())
                .idCliente(v.getCliente().getIdCliente())
                .clienteNombre(v.getCliente().getRazonSocialNombre())
                .clienteDocumento(v.getCliente().getNumeroDocumento())
                .idOrdenServicio(v.getOrdenServicio() != null ? v.getOrdenServicio().getIdOrdenServicio() : null)
                .numeroOrden(v.getOrdenServicio() != null ? v.getOrdenServicio().getNumeroOrden() : null)
                .tipoVenta(v.getTipoVenta())
                .fechaVenta(v.getFechaVenta())
                .subtotal(v.getSubtotal())
                .igv(v.getIgv())
                .total(v.getTotal())
                .saldoPendiente(v.getSaldoPendiente())
                .estadoPago(v.getEstadoPago())
                .estadoVenta(v.getEstadoVenta())
                .motivoAnulacion(v.getMotivoAnulacion())
                .fechaAnulacion(v.getFechaAnulacion())
                .detalles(items)
                .build();
    }

    @Data
    public static class VentaRequest {
        private Long idCliente;
        private Long idOrdenServicio;
        private Long idCotizacion;
        private List<ItemVentaRequest> items;
    }

    @Data
    public static class ItemVentaRequest {
        private DetalleVenta.TipoItemVenta tipoItem;
        private Long idReferencia;
        private Integer cantidad;
        private BigDecimal precioUnitario;
    }

    @Data
    public static class AnularVentaRequest {
        private String motivoAnulacion;
    }

    @Data
    @Builder
    public static class VentaResponse {
        private Long idVenta;
        private String numeroVenta;
        private Long idCliente;
        private String clienteNombre;
        private String clienteDocumento;
        private Long idOrdenServicio;
        private String numeroOrden;
        private Venta.TipoVenta tipoVenta;
        private LocalDateTime fechaVenta;
        private BigDecimal subtotal;
        private BigDecimal igv;
        private BigDecimal total;
        private BigDecimal saldoPendiente;
        private Alquiler.EstadoPago estadoPago;
        private Venta.EstadoVenta estadoVenta;
        private String motivoAnulacion;
        private LocalDateTime fechaAnulacion;
        private List<DetalleVentaResponse> detalles;
    }

    @Data
    @Builder
    public static class DetalleVentaResponse {
        private Long idDetalleVenta;
        private DetalleVenta.TipoItemVenta tipoItem;
        private Long idServicio;
        private Long idProducto;
        private String descripcion;
        private Integer cantidad;
        private BigDecimal precioUnitario;
        private BigDecimal costoUnitario;
        private BigDecimal subtotalLinea;
    }
}
