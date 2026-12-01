package com.api.mgi_b.controller;

import com.api.mgi_b.entity.Alquiler;
import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.DetalleVenta;
import com.api.mgi_b.entity.Empleado;
import com.api.mgi_b.entity.GastoOperativo;
import com.api.mgi_b.entity.OrdenServicio;
import com.api.mgi_b.entity.Pago;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.entity.Venta;
import com.api.mgi_b.repository.AlquilerRepository;
import com.api.mgi_b.repository.CotizacionRepository;
import com.api.mgi_b.repository.EmpleadoRepository;
import com.api.mgi_b.repository.GastoOperativoRepository;
import com.api.mgi_b.repository.OrdenServicioRepository;
import com.api.mgi_b.repository.PagoRepository;
import com.api.mgi_b.repository.ProductoRepository;
import com.api.mgi_b.repository.UsuarioRepository;
import com.api.mgi_b.repository.VentaRepository;
import com.api.mgi_b.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class GastoReporteController {

    private final GastoOperativoRepository gastoRepository;
    private final OrdenServicioRepository ordenServicioRepository;
    private final AlquilerRepository alquilerRepository;
    private final EmpleadoRepository empleadoRepository;
    private final VentaRepository ventaRepository;
    private final PagoRepository pagoRepository;
    private final ProductoRepository productoRepository;
    private final CotizacionRepository cotizacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping("/gastos")
    public List<GastoResponse> listarGastos(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {

        LocalDate fInicio = inicio != null ? inicio : LocalDate.now().withDayOfMonth(1);
        LocalDate fFin = fin != null ? fin : LocalDate.now();

        return gastoRepository.findByFechaGastoBetweenOrderByFechaGastoDesc(fInicio, fFin)
                .stream()
                .map(this::toGastoResponse)
                .toList();
    }

    @PostMapping("/gastos")
    @Transactional
    public ResponseEntity<GastoResponse> registrarGasto(
            @RequestBody GastoRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        if (req.getMonto() == null || req.getMonto().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("El monto del gasto debe ser mayor a 0");
        }

        OrdenServicio orden = null;
        if (req.getIdOrdenServicio() != null) {
            orden = ordenServicioRepository.findById(req.getIdOrdenServicio())
                    .orElseThrow(() -> new RuntimeException("Orden de servicio no encontrada"));
        }

        Alquiler alquiler = null;
        if (req.getIdAlquiler() != null) {
            alquiler = alquilerRepository.findById(req.getIdAlquiler())
                    .orElseThrow(() -> new RuntimeException("Contrato de alquiler no encontrado"));
        }

        Empleado empleado = null;
        if (req.getIdEmpleado() != null) {
            empleado = empleadoRepository.findById(req.getIdEmpleado())
                    .orElseThrow(() -> new RuntimeException("Empleado no encontrado"));
        }

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        GastoOperativo guardado = gastoRepository.save(GastoOperativo.builder()
                .ordenServicio(orden)
                .alquiler(alquiler)
                .empleado(empleado)
                .usuarioRegistro(usuario)
                .concepto(req.getConcepto())
                .categoria(req.getCategoria())
                .monto(req.getMonto().setScale(2, RoundingMode.HALF_UP))
                .numeroComprobanteGasto(req.getNumeroComprobanteGasto())
                .fechaGasto(req.getFechaGasto() != null ? req.getFechaGasto() : LocalDate.now())
                .observacion(req.getObservacion())
                .build());

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "gasto_operativo",
                guardado.getIdGasto().toString(),
                "Registro de gasto operativo: " + guardado.getConcepto() + " por S/ " + guardado.getMonto(),
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toGastoResponse(guardado));
    }

    @GetMapping("/reportes/dashboard")
    public ResponseEntity<DashboardResponse> obtenerDashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {

        LocalDate fInicio = inicio != null ? inicio : LocalDate.now().withDayOfMonth(1);
        LocalDate fFin = fin != null ? fin : LocalDate.now();
        LocalDateTime dtInicio = fInicio.atStartOfDay();
        LocalDateTime dtFin = fFin.atTime(LocalTime.MAX);

        List<Venta> ventasPeriodo = ventaRepository.findByFechaVentaBetweenOrderByFechaVentaDesc(dtInicio, dtFin)
                .stream()
                .filter(v -> v.getEstadoVenta() == Venta.EstadoVenta.EMITIDA)
                .toList();

        BigDecimal ingresosVentas = ventasPeriodo.stream()
                .map(Venta::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal costoDirectoVentas = BigDecimal.ZERO;
        for (Venta v : ventasPeriodo) {
            if (v.getDetalles() != null) {
                for (DetalleVenta d : v.getDetalles()) {
                    BigDecimal costoLinea = d.getCostoUnitario().multiply(BigDecimal.valueOf(d.getCantidad()));
                    costoDirectoVentas = costoDirectoVentas.add(costoLinea);
                }
            }
        }

        List<Alquiler> alquileresPeriodo = alquilerRepository.findAllByOrderByFechaInicioDesc().stream()
                .filter(a -> a.getEstadoAlquiler() != Alquiler.EstadoAlquiler.ANULADO)
                .filter(a -> !a.getFechaInicio().isBefore(fInicio) && !a.getFechaInicio().isAfter(fFin))
                .toList();

        BigDecimal ingresosAlquileres = alquileresPeriodo.stream()
                .map(Alquiler::getMontoTotalAlquiler)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal costoDirectoAlquileres = alquileresPeriodo.stream()
                .map(Alquiler::getCostoOperativo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal gastosOperativos = gastoRepository.findByFechaGastoBetweenOrderByFechaGastoDesc(fInicio, fFin)
                .stream()
                .map(GastoOperativo::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal recaudacionEfectiva = pagoRepository
                .findByFechaAbonoBetweenAndEstado(dtInicio, dtFin, Pago.EstadoRegistroPago.REGISTRADO)
                .stream()
                .map(Pago::getMontoPagado)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal cuentasPorCobrarVentas = ventaRepository.findAll().stream()
                .filter(v -> v.getEstadoVenta() == Venta.EstadoVenta.EMITIDA)
                .map(Venta::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal cuentasPorCobrarAlquileres = alquilerRepository.findAll().stream()
                .filter(a -> a.getEstadoAlquiler() != Alquiler.EstadoAlquiler.ANULADO)
                .map(Alquiler::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal ingresosTotales = ingresosVentas.add(ingresosAlquileres).setScale(2, RoundingMode.HALF_UP);
        BigDecimal costosTotales = costoDirectoVentas.add(costoDirectoAlquileres).add(gastosOperativos)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal utilidadNeta = ingresosTotales.subtract(costosTotales).setScale(2, RoundingMode.HALF_UP);
        BigDecimal cuentasPorCobrar = cuentasPorCobrarVentas.add(cuentasPorCobrarAlquileres)
                .setScale(2, RoundingMode.HALF_UP);

        long ordenesActivas = ordenServicioRepository.findAll().stream()
                .filter(o -> o.getEstadoEjecucion() == OrdenServicio.EstadoEjecucion.PROGRAMADA
                        || o.getEstadoEjecucion() == OrdenServicio.EstadoEjecucion.EN_PROCESO)
                .count();

        long alquileresActivos = alquilerRepository.findAll().stream()
                .filter(a -> a.getEstadoAlquiler() == Alquiler.EstadoAlquiler.ACTIVO)
                .count();

        int productosBajoStock = productoRepository.findProductosBajoStock().size();

        return ResponseEntity.ok(DashboardResponse.builder()
                .fechaInicio(fInicio)
                .fechaFin(fFin)
                .ingresosVentas(ingresosVentas)
                .ingresosAlquileres(ingresosAlquileres)
                .ingresosTotales(ingresosTotales)
                .costosDirectos(costoDirectoVentas.add(costoDirectoAlquileres))
                .gastosOperativos(gastosOperativos)
                .utilidadNeta(utilidadNeta)
                .recaudacionEfectiva(recaudacionEfectiva)
                .cuentasPorCobrar(cuentasPorCobrar)
                .cantidadVentasEmitidas(ventasPeriodo.size())
                .ordenesActivas(ordenesActivas)
                .alquileresActivos(alquileresActivos)
                .productosBajoStock(productosBajoStock)
                .build());
    }

    private GastoResponse toGastoResponse(GastoOperativo g) {
        String empleadoNombre = g.getEmpleado() != null
                ? g.getEmpleado().getNombres() + " " + g.getEmpleado().getApellidos()
                : null;

        return GastoResponse.builder()
                .idGasto(g.getIdGasto())
                .idOrdenServicio(g.getOrdenServicio() != null ? g.getOrdenServicio().getIdOrdenServicio() : null)
                .numeroOrden(g.getOrdenServicio() != null ? g.getOrdenServicio().getNumeroOrden() : null)
                .idAlquiler(g.getAlquiler() != null ? g.getAlquiler().getIdAlquiler() : null)
                .numeroContrato(g.getAlquiler() != null ? g.getAlquiler().getNumeroContrato() : null)
                .idEmpleado(g.getEmpleado() != null ? g.getEmpleado().getIdEmpleado() : null)
                .empleadoNombre(empleadoNombre)
                .concepto(g.getConcepto())
                .categoria(g.getCategoria())
                .monto(g.getMonto())
                .numeroComprobanteGasto(g.getNumeroComprobanteGasto())
                .fechaGasto(g.getFechaGasto())
                .observacion(g.getObservacion())
                .build();
    }

    @Data
    public static class GastoRequest {
        private Long idOrdenServicio;
        private Long idAlquiler;
        private Long idEmpleado;
        private String concepto;
        private GastoOperativo.CategoriaGasto categoria;
        private BigDecimal monto;
        private String numeroComprobanteGasto;
        private LocalDate fechaGasto;
        private String observacion;
    }

    @Data
    @Builder
    public static class GastoResponse {
        private Long idGasto;
        private Long idOrdenServicio;
        private String numeroOrden;
        private Long idAlquiler;
        private String numeroContrato;
        private Long idEmpleado;
        private String empleadoNombre;
        private String concepto;
        private GastoOperativo.CategoriaGasto categoria;
        private BigDecimal monto;
        private String numeroComprobanteGasto;
        private LocalDate fechaGasto;
        private String observacion;
    }

    @Data
    @Builder
    public static class DashboardResponse {
        private LocalDate fechaInicio;
        private LocalDate fechaFin;
        private BigDecimal ingresosVentas;
        private BigDecimal ingresosAlquileres;
        private BigDecimal ingresosTotales;
        private BigDecimal costosDirectos;
        private BigDecimal gastosOperativos;
        private BigDecimal utilidadNeta;
        private BigDecimal recaudacionEfectiva;
        private BigDecimal cuentasPorCobrar;
        private Integer cantidadVentasEmitidas;
        private Long ordenesActivas;
        private Long alquileresActivos;
        private Integer productosBajoStock;
    }
}