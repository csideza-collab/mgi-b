package com.api.mgi_b.controller;

import com.api.mgi_b.entity.Alquiler;
import com.api.mgi_b.entity.BitacoraAuditoria;
import com.api.mgi_b.entity.Cliente;
import com.api.mgi_b.entity.Cotizacion;
import com.api.mgi_b.entity.Empleado;
import com.api.mgi_b.entity.Equipo;
import com.api.mgi_b.entity.Servicio;
import com.api.mgi_b.entity.Usuario;
import com.api.mgi_b.repository.AlquilerRepository;
import com.api.mgi_b.repository.ClienteRepository;
import com.api.mgi_b.repository.CotizacionRepository;
import com.api.mgi_b.repository.EmpleadoRepository;
import com.api.mgi_b.repository.EquipoRepository;
import com.api.mgi_b.repository.ServicioRepository;
import com.api.mgi_b.repository.UsuarioRepository;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@RestController
@RequestMapping("/api/alquileres")
@RequiredArgsConstructor
public class AlquilerController {

    private final AlquilerRepository alquilerRepository;
    private final ClienteRepository clienteRepository;
    private final EquipoRepository equipoRepository;
    private final ServicioRepository servicioRepository;
    private final EmpleadoRepository empleadoRepository;
    private final CotizacionRepository cotizacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    @GetMapping
    public List<AlquilerResponse> listar(@RequestParam(required = false) Long idCliente) {
        List<Alquiler> lista = idCliente != null
                ? alquilerRepository.findByClienteIdClienteOrderByFechaInicioDesc(idCliente)
                : alquilerRepository.findAllByOrderByFechaInicioDesc();
        return lista.stream().map(this::toResponse).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<AlquilerResponse> obtenerPorId(@PathVariable Long id) {
        Alquiler alquiler = alquilerRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Contrato de alquiler no encontrado"));
        return ResponseEntity.ok(toResponse(alquiler));
    }

    @GetMapping("/por-vencer")
    public List<AlquilerResponse> listarPorVencer() {
        LocalDate hoy = LocalDate.now();
        return alquilerRepository
                .findByEstadoAlquilerAndFechaFinProgramadaBetween(Alquiler.EstadoAlquiler.ACTIVO, hoy, hoy.plusDays(3))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<AlquilerResponse> registrar(
            @RequestBody AlquilerRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        if (req.getIdEquipo() == null && req.getIdServicio() == null) {
            throw new RuntimeException("Debe seleccionar un equipo o un servicio de alquiler");
        }

        Cliente cliente = clienteRepository.findById(req.getIdCliente())
                .orElseThrow(() -> new RuntimeException("Cliente no encontrado"));

        Empleado tecnico = empleadoRepository.findById(req.getIdTecnicoEntrega())
                .orElseThrow(() -> new RuntimeException("Técnico de entrega no encontrado"));

        Cotizacion cotizacion = null;
        if (req.getIdCotizacion() != null) {
            cotizacion = cotizacionRepository.findById(req.getIdCotizacion())
                    .orElseThrow(() -> new RuntimeException("Cotización no encontrada"));
            if (cotizacion.getEstado() == Cotizacion.EstadoCotizacion.ENVIADA
                    || cotizacion.getEstado() == Cotizacion.EstadoCotizacion.BORRADOR) {
                cotizacion.setEstado(Cotizacion.EstadoCotizacion.ACEPTADA);
                cotizacionRepository.save(cotizacion);
            }
        }

        Equipo equipo = null;
        if (req.getIdEquipo() != null) {
            equipo = equipoRepository.findById(req.getIdEquipo())
                    .orElseThrow(() -> new RuntimeException("Equipo no encontrado"));
            if (equipo.getEstadoOperativo() != Equipo.EstadoOperativo.DISPONIBLE) {
                throw new RuntimeException("El equipo " + equipo.getCodigoInventario() + " no está disponible (Estado: " + equipo.getEstadoOperativo() + ")");
            }
            equipo.setEstadoOperativo(Equipo.EstadoOperativo.ALQUILADO);
            equipoRepository.save(equipo);
        }

        Servicio servicio = null;
        if (req.getIdServicio() != null) {
            servicio = servicioRepository.findById(req.getIdServicio())
                    .orElseThrow(() -> new RuntimeException("Servicio no encontrado"));
        }

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName())
                .orElseThrow(() -> new RuntimeException("Usuario no autenticado"));

        long dias = Math.max(1, ChronoUnit.DAYS.between(req.getFechaInicio(), req.getFechaFinProgramada()) + 1);

        BigDecimal montoAlquiler = req.getMontoAlquiler();
        if (montoAlquiler == null) {
            if (equipo != null) {
                montoAlquiler = equipo.getTarifaAlquilerDia().multiply(BigDecimal.valueOf(dias));
            } else {
                montoAlquiler = servicio.getTarifaComercial().multiply(BigDecimal.valueOf(dias));
            }
        }
        montoAlquiler = montoAlquiler.setScale(2, RoundingMode.HALF_UP);

        BigDecimal costoOperativo = req.getCostoOperativo();
        if (costoOperativo == null) {
            if (equipo != null) {
                costoOperativo = equipo.getCostoOperativoBase();
            } else {
                costoOperativo = servicio.getCostoBase();
            }
        }

        long correlativo = alquilerRepository.count() + 1;
        String numeroContrato = String.format("ALQ-%04d", correlativo);

        Alquiler nuevo = alquilerRepository.save(Alquiler.builder()
                .numeroContrato(numeroContrato)
                .cotizacion(cotizacion)
                .cliente(cliente)
                .equipo(equipo)
                .servicio(servicio)
                .tecnicoEntrega(tecnico)
                .usuarioRegistro(usuario)
                .fechaInicio(req.getFechaInicio())
                .fechaFinProgramada(req.getFechaFinProgramada())
                .costoOperativo(costoOperativo)
                .montoAlquiler(montoAlquiler)
                .penalidadDanos(BigDecimal.ZERO)
                .montoTotalAlquiler(montoAlquiler)
                .saldoPendiente(montoAlquiler)
                .estadoPago(Alquiler.EstadoPago.PENDIENTE)
                .estadoAlquiler(Alquiler.EstadoAlquiler.ACTIVO)
                .estadoDevolucion(Alquiler.EstadoDevolucion.PENDIENTE)
                .build());

        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.INSERT,
                "alquiler",
                nuevo.getIdAlquiler().toString(),
                "Registro de alquiler " + numeroContrato + " para cliente " + cliente.getRazonSocialNombre(),
                httpReq);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(nuevo));
    }

    @PutMapping("/{id}/devolucion")
    @Transactional
    public ResponseEntity<AlquilerResponse> registrarDevolucion(
            @PathVariable Long id,
            @RequestBody DevolucionAlquilerRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {

        Alquiler alquiler = alquilerRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Contrato de alquiler no encontrado"));

        if (alquiler.getEstadoAlquiler() != Alquiler.EstadoAlquiler.ACTIVO) {
            throw new RuntimeException("El contrato ya fue cerrado o anulado");
        }

        BigDecimal penalidad = req.getPenalidadDanos() != null
                ? req.getPenalidadDanos().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        if (penalidad.compareTo(BigDecimal.ZERO) < 0) {
            throw new RuntimeException("La penalidad por daños no puede ser negativa");
        }

        alquiler.setFechaDevolucionReal(LocalDateTime.now());
        alquiler.setEstadoDevolucion(req.getEstadoDevolucion());
        alquiler.setObservacionesInspeccion(req.getObservacionesInspeccion());
        alquiler.setPenalidadDanos(penalidad);

        if (req.getCostoOperativo() != null) {
            alquiler.setCostoOperativo(req.getCostoOperativo());
        }

        BigDecimal nuevoTotal = alquiler.getMontoAlquiler().add(penalidad).setScale(2, RoundingMode.HALF_UP);
        BigDecimal nuevoSaldo = alquiler.getSaldoPendiente().add(penalidad).setScale(2, RoundingMode.HALF_UP);

        alquiler.setMontoTotalAlquiler(nuevoTotal);
        alquiler.setSaldoPendiente(nuevoSaldo);

        if (nuevoSaldo.compareTo(BigDecimal.ZERO) == 0) {
            alquiler.setEstadoPago(Alquiler.EstadoPago.PAGADO);
            alquiler.setEstadoAlquiler(Alquiler.EstadoAlquiler.LIQUIDADO);
        } else {
            if (nuevoSaldo.compareTo(nuevoTotal) < 0) {
                alquiler.setEstadoPago(Alquiler.EstadoPago.PAGO_PARCIAL);
            }
            alquiler.setEstadoAlquiler(Alquiler.EstadoAlquiler.FINALIZADO);
        }

        if (alquiler.getEquipo() != null) {
            Equipo eq = alquiler.getEquipo();
            if (req.getEstadoDevolucion() == Alquiler.EstadoDevolucion.CON_DANOS) {
                eq.setEstadoOperativo(Equipo.EstadoOperativo.DANADO);
            } else {
                eq.setEstadoOperativo(Equipo.EstadoOperativo.DISPONIBLE);
            }
            equipoRepository.save(eq);
        }

        alquilerRepository.save(alquiler);

        Usuario usuario = usuarioRepository.findByCorreoAndEstadoTrue(auth.getName()).orElse(null);
        auditoriaService.registrar(
                usuario,
                BitacoraAuditoria.AccionAuditoria.UPDATE,
                "alquiler",
                alquiler.getIdAlquiler().toString(),
                "Devolución de contrato " + alquiler.getNumeroContrato() + " (" + req.getEstadoDevolucion() + ")",
                httpReq);

        return ResponseEntity.ok(toResponse(alquiler));
    }

    private AlquilerResponse toResponse(Alquiler a) {
        String tecnicoNombre = a.getTecnicoEntrega() != null
                ? a.getTecnicoEntrega().getNombres() + " " + a.getTecnicoEntrega().getApellidos()
                : "";

        return AlquilerResponse.builder()
                .idAlquiler(a.getIdAlquiler())
                .numeroContrato(a.getNumeroContrato())
                .idCotizacion(a.getCotizacion() != null ? a.getCotizacion().getIdCotizacion() : null)
                .numeroCotizacion(a.getCotizacion() != null ? a.getCotizacion().getNumeroCotizacion() : null)
                .idCliente(a.getCliente().getIdCliente())
                .clienteNombre(a.getCliente().getRazonSocialNombre())
                .clienteDocumento(a.getCliente().getNumeroDocumento())
                .idEquipo(a.getEquipo() != null ? a.getEquipo().getIdEquipo() : null)
                .equipoCodigo(a.getEquipo() != null ? a.getEquipo().getCodigoInventario() : null)
                .equipoNombre(a.getEquipo() != null ? a.getEquipo().getNombre() : null)
                .idServicio(a.getServicio() != null ? a.getServicio().getIdServicio() : null)
                .servicioNombre(a.getServicio() != null ? a.getServicio().getNombre() : null)
                .idTecnicoEntrega(a.getTecnicoEntrega().getIdEmpleado())
                .tecnicoNombre(tecnicoNombre)
                .fechaInicio(a.getFechaInicio())
                .fechaFinProgramada(a.getFechaFinProgramada())
                .fechaDevolucionReal(a.getFechaDevolucionReal())
                .costoOperativo(a.getCostoOperativo())
                .montoAlquiler(a.getMontoAlquiler())
                .penalidadDanos(a.getPenalidadDanos())
                .montoTotalAlquiler(a.getMontoTotalAlquiler())
                .saldoPendiente(a.getSaldoPendiente())
                .estadoPago(a.getEstadoPago())
                .estadoAlquiler(a.getEstadoAlquiler())
                .estadoDevolucion(a.getEstadoDevolucion())
                .observacionesInspeccion(a.getObservacionesInspeccion())
                .build();
    }

    @Data
    public static class AlquilerRequest {
        private Long idCotizacion;
        private Long idCliente;
        private Long idEquipo;
        private Long idServicio;
        private Long idTecnicoEntrega;
        private LocalDate fechaInicio;
        private LocalDate fechaFinProgramada;
        private BigDecimal costoOperativo;
        private BigDecimal montoAlquiler;
    }

    @Data
    public static class DevolucionAlquilerRequest {
        private Alquiler.EstadoDevolucion estadoDevolucion;
        private BigDecimal penalidadDanos;
        private BigDecimal costoOperativo;
        private String observacionesInspeccion;
    }

    @Data
    @Builder
    public static class AlquilerResponse {
        private Long idAlquiler;
        private String numeroContrato;
        private Long idCotizacion;
        private String numeroCotizacion;
        private Long idCliente;
        private String clienteNombre;
        private String clienteDocumento;
        private Long idEquipo;
        private String equipoCodigo;
        private String equipoNombre;
        private Long idServicio;
        private String servicioNombre;
        private Long idTecnicoEntrega;
        private String tecnicoNombre;
        private LocalDate fechaInicio;
        private LocalDate fechaFinProgramada;
        private LocalDateTime fechaDevolucionReal;
        private BigDecimal costoOperativo;
        private BigDecimal montoAlquiler;
        private BigDecimal penalidadDanos;
        private BigDecimal montoTotalAlquiler;
        private BigDecimal saldoPendiente;
        private Alquiler.EstadoPago estadoPago;
        private Alquiler.EstadoAlquiler estadoAlquiler;
        private Alquiler.EstadoDevolucion estadoDevolucion;
        private String observacionesInspeccion;
    }
}
